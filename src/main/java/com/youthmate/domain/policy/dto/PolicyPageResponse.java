package com.youthmate.domain.policy.dto;

import java.util.List;

public record PolicyPageResponse(List<PolicySummaryResponse> items, int page, int size, long totalCount) {
}
