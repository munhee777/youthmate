package com.youthmate.domain.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.domain.user.entity.AuthEmailToken;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.mail.AuthMailEvent;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 가입·인증 서비스 흐름. 트랜잭션을 롤백하므로 커밋 후 메일 발송은 일어나지 않고, 발행된 이벤트로 확인한다. */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class SignupFlowTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired SignupService signupService;
    @Autowired EmailVerificationService emailVerificationService;
    @Autowired UserAuthIdentityRepository identityRepository;
    @Autowired EntityManager em;
    @Autowired ApplicationEvents events;

    private final String email = "user-" + UUID.randomUUID() + "@test.com";

    @Test
    void 새_이메일로_가입하면_계정과_동의와_인증_토큰이_생긴다() {
        signupService.signup(email.toUpperCase(), PASSWORD);

        UserAuthIdentity identity = findIdentity();
        assertThat(identity.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(PASSWORD);
        assertThat(identity.isEmailVerified()).isFalse();
        assertThat(count("select count(c) from UserConsent c where c.user = :owner", identity)).isEqualTo(2);
        assertThat(unusedTokens(identity)).hasSize(1);
        assertThat(verificationMails()).hasSize(1);
    }

    @Test
    void 미인증_계정으로_다시_가입하면_비밀번호는_그대로_두고_토큰만_새로_발급한다() {
        signupService.signup(email, PASSWORD);
        String originalHash = findIdentity().getPasswordHash();

        signupService.signup(email, "Other0pass!");

        UserAuthIdentity identity = findIdentity();
        assertThat(identity.getPasswordHash()).isEqualTo(originalHash);
        assertThat(unusedTokens(identity)).hasSize(1);  // 이전 토큰은 무효화
        assertThat(verificationMails()).hasSize(2);
    }

    @Test
    void 인증된_계정으로_다시_가입하면_안내_메일만_보낸다() {
        signupService.signup(email, PASSWORD);
        emailVerificationService.confirm(lastRawToken());

        signupService.signup(email, PASSWORD);

        assertThat(events.stream(AuthMailEvent.AlreadyRegistered.class)).hasSize(1);
        assertThat(verificationMails()).hasSize(1);
    }

    @Test
    void 인증_링크로_인증을_완료하고_같은_링크는_다시_쓸_수_없다() {
        signupService.signup(email, PASSWORD);
        String rawToken = lastRawToken();

        emailVerificationService.confirm(rawToken);
        em.flush();
        em.clear();

        assertThat(findIdentity().isEmailVerified()).isTrue();
        assertThatThrownBy(() -> emailVerificationService.confirm(rawToken))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_EMAIL_TOKEN);
    }

    @Test
    void 재발송하면_이전_링크는_무효가_된다() {
        signupService.signup(email, PASSWORD);
        String oldToken = lastRawToken();

        emailVerificationService.resend(email);

        assertThatThrownBy(() -> emailVerificationService.confirm(oldToken))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_EMAIL_TOKEN);
        emailVerificationService.confirm(lastRawToken());
    }

    @Test
    void 만료된_링크는_만료_에러를_낸다() {
        signupService.signup(email, PASSWORD);
        String rawToken = lastRawToken();
        em.createQuery("update AuthEmailToken t set t.expiresAt = :past")
                .setParameter("past", Instant.now().minusSeconds(1))
                .executeUpdate();
        em.clear();

        assertThatThrownBy(() -> emailVerificationService.confirm(rawToken))
                .extracting("errorCode").isEqualTo(ErrorCode.EXPIRED_EMAIL_TOKEN);
    }

    @Test
    void 없는_계정에_재발송을_요청해도_에러_없이_아무것도_보내지_않는다() {
        emailVerificationService.resend(email);

        assertThat(verificationMails()).isEmpty();
    }

    private UserAuthIdentity findIdentity() {
        return identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, email).orElseThrow();
    }

    private List<AuthMailEvent.Verification> verificationMails() {
        return events.stream(AuthMailEvent.Verification.class).toList();
    }

    private String lastRawToken() {
        return verificationMails().getLast().rawToken();
    }

    private List<AuthEmailToken> unusedTokens(UserAuthIdentity identity) {
        return em.createQuery("select t from AuthEmailToken t where t.identity = :identity and t.usedAt is null",
                        AuthEmailToken.class)
                .setParameter("identity", identity)
                .getResultList();
    }

    private long count(String jpql, UserAuthIdentity identity) {
        return em.createQuery(jpql, Long.class).setParameter("owner", identity.getUser()).getSingleResult();
    }
}
