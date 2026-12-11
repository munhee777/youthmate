package com.youthmate.domain.policy.search;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 유료 API라 기본은 꺼 두고, 동기화 한 번에 보낼 글 수와 검색 횟수(한국 날짜 기준 하루)를 제한한다
@ConfigurationProperties(prefix = "youthmate.ai-search")
public record AiSearchProperties(
        boolean enabled, String model, int maxTextsPerRun, int batchSize, int userDailyLimit, int serviceDailyLimit,
        Duration timeout, double lowRelevanceDistance, double noResultDistance) {

    public AiSearchProperties {
        if (lowRelevanceDistance > noResultDistance) {
            throw new IllegalArgumentException("low-relevance-distance는 no-result-distance 이하여야 한다");
        }
    }
}
