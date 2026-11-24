package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import java.util.List;
import java.util.Map;

// counts는 결과 필터와 상관없이 전체 판정 결과별 개수
public record EligibilityPageResponse(
        List<EligibilitySummary> items, Map<AssessmentStatus, Long> counts, int page, int size, long totalCount) {
}
