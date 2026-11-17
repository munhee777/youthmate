package com.youthmate.domain.user.service;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import com.youthmate.domain.user.mail.AuthMailEvent;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private final EmailTokenService emailTokenService;
    private final UserAuthIdentityRepository identityRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthProperties authProperties;

    @Transactional
    public void issueVerification(UserAuthIdentity identity) {
        String rawToken = emailTokenService.issue(identity, EmailTokenPurpose.EMAIL_VERIFICATION,
                authProperties.emailVerificationTtl());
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
        emailTokenService.consume(rawToken, EmailTokenPurpose.EMAIL_VERIFICATION)
                .getIdentity()
                .markEmailVerified(Instant.now());
    }
}
