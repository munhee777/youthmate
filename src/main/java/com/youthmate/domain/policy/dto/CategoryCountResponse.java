package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.PolicyCategory;

public record CategoryCountResponse(PolicyCategory category, long count, long openCount) {
}
