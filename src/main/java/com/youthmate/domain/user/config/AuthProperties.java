package com.youthmate.domain.user.config;

import java.net.URI;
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

    public AuthProperties {
        // 도메인 환경 변수가 빠지면 깨진 링크가 메일로 나가므로 기동 단계에서 막는다
        requireHost(emailVerificationUrl);
        requireHost(passwordResetUrl);
    }

    private static void requireHost(String url) {
        if (URI.create(url).getHost() == null) {
            throw new IllegalStateException("메일 링크 주소에 도메인이 없습니다: " + url);
        }
    }
}
