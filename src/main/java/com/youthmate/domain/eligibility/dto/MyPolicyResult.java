package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;

public record MyPolicyResult(long policyId, AssessmentStatus result, boolean openToAll) {
}
