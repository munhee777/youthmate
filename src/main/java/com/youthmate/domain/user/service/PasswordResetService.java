package com.youthmate.domain.user.service;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import com.youthmate.domain.user.mail.AuthMailEvent;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserAuthIdentityRepository identityRepository;
    private final EmailTokenService emailTokenService;
    private final EmailVerificationService emailVerificationService;
    private final RefreshTokenStore refreshTokenStore;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthProperties authProperties;
    private final AuthRateLimits rateLimits;

    @Transactional
    public void request(String email) {
        identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, UserAuthIdentity.normalizeEmail(email))
                .ifPresent(identity -> {
                    if (!identity.isEmailVerified()) {
                        emailVerificationService.issueVerification(identity);
                        return;
                    }
                    String rawToken = emailTokenService.issue(identity, EmailTokenPurpose.PASSWORD_RESET,
                            authProperties.passwordResetTtl());
                    eventPublisher.publishEvent(
                            new AuthMailEvent.PasswordReset(identity.getLoginEmailNormalized(), rawToken));
                });
    }

    @Transactional
    public void confirm(String rawToken, String newPassword) {
        UserAuthIdentity identity = emailTokenService.consume(rawToken, EmailTokenPurpose.PASSWORD_RESET).getIdentity();
        identity.changePassword(passwordEncoder.encode(newPassword));
        refreshTokenStore.deleteAllOf(identity.getUser().getId());
        rateLimits.resetLoginFailures(identity.getLoginEmailNormalized());
        eventPublisher.publishEvent(new AuthMailEvent.PasswordChanged(identity.getLoginEmailNormalized()));
    }
}
