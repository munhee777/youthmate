package com.youthmate.domain.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.mail.AuthMailEvent;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@RecordApplicationEvents
class PasswordResetFlowTest {

    private static final String OLD_PASSWORD = "Passw0rd!";
    private static final String NEW_PASSWORD = "NewPassw0rd!";

    @Autowired PasswordResetService passwordResetService;
    @Autowired EmailVerificationService emailVerificationService;
    @Autowired TokenService tokenService;
    @Autowired AuthRateLimits rateLimits;
    @Autowired UserRepository userRepository;
    @Autowired UserAuthIdentityRepository identityRepository;
    @Autowired RefreshTokenStore refreshTokenStore;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired EntityManager em;
    @Autowired ApplicationEvents events;

    private final String email = "reset-" + UUID.randomUUID() + "@test.com";
    private Long userId;

    @AfterEach
    void cleanUpRedis() {
        if (userId != null) {
            refreshTokenStore.deleteAllOf(userId);
        }
    }

    @Test
    void 재설정하면_비밀번호가_바뀌고_모든_로그인이_폐기되며_알림_메일이_간다() {
        createUser(true);
        String refreshToken = tokenService.issue(userId).refreshToken();

        passwordResetService.request(email);
        passwordResetService.confirm(lastResetToken(), NEW_PASSWORD);
        em.flush();
        em.clear();

        String hash = findIdentity().getPasswordHash();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, hash)).isTrue();
        assertThat(passwordEncoder.matches(OLD_PASSWORD, hash)).isFalse();
        assertThatThrownBy(() -> tokenService.rotate(refreshToken))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        assertThat(events.stream(AuthMailEvent.PasswordChanged.class)).hasSize(1);
    }

    @Test
    void 재설정_링크는_한_번만_쓸_수_있다() {
        createUser(true);
        passwordResetService.request(email);
        String token = lastResetToken();

        passwordResetService.confirm(token, NEW_PASSWORD);

        assertThatThrownBy(() -> passwordResetService.confirm(token, "Another0pass!"))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_EMAIL_TOKEN);
    }

    @Test
    void 다시_요청하면_이전_링크는_무효가_된다() {
        createUser(true);
        passwordResetService.request(email);
        String oldToken = lastResetToken();

        passwordResetService.request(email);

        assertThatThrownBy(() -> passwordResetService.confirm(oldToken, NEW_PASSWORD))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_EMAIL_TOKEN);
        passwordResetService.confirm(lastResetToken(), NEW_PASSWORD);
    }

    @Test
    void 만료된_링크는_만료_에러() {
        createUser(true);
        passwordResetService.request(email);
        String token = lastResetToken();
        em.createQuery("update AuthEmailToken t set t.expiresAt = :past")
                .setParameter("past", Instant.now().minusSeconds(1))
                .executeUpdate();
        em.clear();

        assertThatThrownBy(() -> passwordResetService.confirm(token, NEW_PASSWORD))
                .extracting("errorCode").isEqualTo(ErrorCode.EXPIRED_EMAIL_TOKEN);
    }

    @Test
    void 미인증_계정은_재설정_대신_인증_메일을_받는다() {
        createUser(false);

        passwordResetService.request(email);

        assertThat(events.stream(AuthMailEvent.PasswordReset.class)).isEmpty();
        assertThat(events.stream(AuthMailEvent.Verification.class)).hasSize(1);
    }

    @Test
    void 없는_계정은_아무_메일도_받지_않는다() {
        passwordResetService.request(email);

        assertThat(events.stream(AuthMailEvent.class)).isEmpty();
    }

    @Test
    void 인증_메일_토큰으로는_비밀번호를_바꿀_수_없다() {
        createUser(false);
        emailVerificationService.issueVerification(findIdentity());
        String verificationToken = events.stream(AuthMailEvent.Verification.class).toList().getLast().rawToken();

        assertThatThrownBy(() -> passwordResetService.confirm(verificationToken, NEW_PASSWORD))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_EMAIL_TOKEN);
    }

    private void createUser(boolean verified) {
        User user = userRepository.save(User.create());
        UserAuthIdentity identity = UserAuthIdentity.local(user, email, passwordEncoder.encode(OLD_PASSWORD));
        if (verified) {
            identity.markEmailVerified(Instant.now());
        }
        identityRepository.saveAndFlush(identity);
        userId = user.getId();
    }

    private UserAuthIdentity findIdentity() {
        return identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, email).orElseThrow();
    }

    private String lastResetToken() {
        return events.stream(AuthMailEvent.PasswordReset.class).toList().getLast().rawToken();
    }

    @Test
    void 재설정하면_유예_중인_토큰도_폐기되고_로그인_실패_잠금이_풀린다() {
        createUser(true);
        String rotated = tokenService.issue(userId).refreshToken();
        tokenService.rotate(rotated);
        for (int i = 0; i < 5; i++) {
            rateLimits.recordLoginFailure(email);
        }

        passwordResetService.request(email);
        passwordResetService.confirm(lastResetToken(), NEW_PASSWORD);

        assertThatThrownBy(() -> tokenService.rotate(rotated))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        assertThatCode(() -> rateLimits.ensureLoginNotLocked(email)).doesNotThrowAnyException();
    }
}
