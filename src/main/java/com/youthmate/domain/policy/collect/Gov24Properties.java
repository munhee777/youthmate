package com.youthmate.domain.policy.collect;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

// service-key는 application.secret.properties에만 둔다
@ConfigurationProperties(prefix = "youthmate.gov24")
public record Gov24Properties(String serviceKey, String baseUrl, int pageSize, Duration timeout, Sync sync) {

    public record Sync(boolean enabled, boolean runOnStartup, Duration archiveAfter) {
    }
}
