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

    @Transactional
    public void issueVerification(UserAuthIdentity identity) {
        Instant now = Instant.now();
        // 벌크 UPDATE는 영속성 컨텍스트에 올라온 토큰과 값이 어긋나서 엔티티로 처리
        tokenRepository.findByIdentityAndPurposeAndUsedAtIsNull(identity, EmailTokenPurpose.EMAIL_VERIFICATION)
                .forEach(token -> token.invalidate(now));

        String rawToken = SecureTokens.newRawToken();
        tokenRepository.save(AuthEmailToken.issue(identity, EmailTokenPurpose.EMAIL_VERIFICATION,
                SecureTokens.hash(rawToken), now.plus(authProperties.emailVerificationTtl())));
        eventPublisher.publishEvent(new AuthMailEvent.Verification(identity.getLoginEmailNormalized(), rawToken));
    }

    @Transactional
    public void resend(String email) {
        identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, UserAuthIdentity.normalizeEmail(email))
                .filter(identity -> !identity.isEmailVerified())
                .ifPresent(this::issueVerification);
    }

    @Transactional
    public void confirm(String rawToken) {
        AuthEmailToken token = tokenRepository
                .findByTokenHashAndPurpose(SecureTokens.hash(rawToken), EmailTokenPurpose.EMAIL_VERIFICATION)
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
