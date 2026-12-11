package com.youthmate.domain.policy.dto;

import java.util.List;

public record AiSearchResponse(List<PolicySummaryResponse> items, int page, int size, long totalCount,
                               boolean lowRelevance) {
}
