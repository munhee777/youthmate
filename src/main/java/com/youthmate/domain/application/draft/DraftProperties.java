package com.youthmate.domain.application.draft;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 유료 API라 사용자별·서비스 전체 하루 생성 횟수를 제한한다
@ConfigurationProperties(prefix = "youthmate.draft")
public record DraftProperties(String model, int userDailyLimit, int serviceDailyLimit) {
}
