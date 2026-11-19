package com.youthmate.domain.policy.dto;

import java.util.List;

public record SavedPolicyPageResponse(List<SavedPolicyResponse> items, int page, int size, long totalCount) {
}
