package com.youthmate.domain.user.service;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.domain.user.entity.AuthEmailToken;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import com.youthmate.domain.user.mail.AuthMailEvent;
import com.youthmate.domain.user.repository.AuthEmailTokenRepository;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private final AuthEmailTokenRepository tokenRepository;
    private final UserAuthIdentityRepository identityRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthProperties authProperties;

    /** 이전 미사용 인증 토큰을 무효화하고 새 토큰을 발급해 인증 메일을 보낸다(커밋 후 발송). */
    @Transactional
    public void issueVerification(UserAuthIdentity identity) {
        Instant now = Instant.now();
        // 벌크 UPDATE 대신 엔티티로 처리: 이미 메모리에 올라온 토큰 객체와 DB 값이 어긋나지 않게 한다
        tokenRepository.findByIdentityAndPurposeAndUsedAtIsNull(identity, EmailTokenPurpose.EMAIL_VERIFICATION)
                .forEach(token -> token.invalidate(now));

        String rawToken = EmailTokens.newRawToken();
        tokenRepository.save(AuthEmailToken.issue(identity, EmailTokenPurpose.EMAIL_VERIFICATION,
                EmailTokens.hash(rawToken), now.plus(authProperties.emailVerificationTtl())));
        eventPublisher.publishEvent(new AuthMailEvent.Verification(identity.getLoginEmailNormalized(), rawToken));
    }

    /** 미인증 LOCAL 계정에만 재발송한다. 계정이 없거나 이미 인증됐어도 호출자에게는 차이를 드러내지 않는다. */
    @Transactional
    public void resend(String email) {
        identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, UserAuthIdentity.normalizeEmail(email))
                .filter(identity -> !identity.isEmailVerified())
                .ifPresent(this::issueVerification);
    }

    /** 메일 링크의 토큰으로 인증을 완료한다. */
    @Transactional
    public void confirm(String rawToken) {
        AuthEmailToken token = tokenRepository
                .findByTokenHashAndPurpose(EmailTokens.hash(rawToken), EmailTokenPurpose.EMAIL_VERIFICATION)
                .filter(t -> !t.isUsed())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_EMAIL_TOKEN));

        Instant now = Instant.now();
        if (token.isExpired(now)) {
            throw new BusinessException(ErrorCode.EXPIRED_EMAIL_TOKEN);
        }
        token.use(now);
        token.getIdentity().markEmailVerified(now);
    }
}
