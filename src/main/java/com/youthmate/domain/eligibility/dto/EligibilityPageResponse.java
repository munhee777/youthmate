package com.youthmate.domain.eligibility.dto;

import java.util.List;

public record EligibilityPageResponse(List<EligibilitySummary> items, int page, int size, long totalCount) {
}
