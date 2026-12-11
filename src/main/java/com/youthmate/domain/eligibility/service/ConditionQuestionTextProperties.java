package com.youthmate.domain.eligibility.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 유료 API라 기본은 꺼 두고, 한 번의 동기화에서 부를 수 있는 횟수를 제한한다. 캐시 읽기는 꺼져 있어도 한다
@ConfigurationProperties(prefix = "youthmate.question-text")
public record ConditionQuestionTextProperties(boolean enabled, int maxCallsPerRun, String model) {
}
