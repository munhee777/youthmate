package com.youthmate.domain.policy.collect;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 인증키는 정부24와 같은 공공데이터포털 키를 쓴다(application.secret.properties의 youthmate.gov24.service-key)
@ConfigurationProperties(prefix = "youthmate.bokjiro")
public record BokjiroProperties(String serviceKey, String baseUrl, int pageSize, Duration timeout, Sync sync) {

    public record Sync(boolean enabled, boolean runOnStartup, Duration archiveAfter) {
    }
}
