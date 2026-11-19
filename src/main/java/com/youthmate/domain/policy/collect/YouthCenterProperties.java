package com.youthmate.domain.policy.collect;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

// api-key는 application.secret.properties에만 둔다
@ConfigurationProperties(prefix = "youthmate.youth-center")
public record YouthCenterProperties(
        String apiKey,
        String baseUrl,
        int pageSize,
        Duration timeout,
        Sync sync) {

    public record Sync(boolean enabled, boolean runOnStartup, Duration archiveAfter) {
    }
}
