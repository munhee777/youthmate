package com.youthmate.domain.user.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "youthmate.auth")
public record AuthProperties(
        String emailVerificationUrl,
        Duration emailVerificationTtl,
        String termsVersion,
        String privacyVersion,
        String aiTransferVersion,
        String passwordResetUrl,
        Duration passwordResetTtl) {
}
