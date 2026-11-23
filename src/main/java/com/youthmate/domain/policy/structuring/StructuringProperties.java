package com.youthmate.domain.policy.structuring;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 유료 API라 기본은 꺼 두고, 한 번의 수집에서 부를 수 있는 횟수를 제한한다
@ConfigurationProperties(prefix = "youthmate.structuring")
public record StructuringProperties(boolean enabled, int maxCallsPerRun) {
}
