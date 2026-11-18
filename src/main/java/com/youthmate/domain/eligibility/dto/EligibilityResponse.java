package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ConditionResult;
import com.youthmate.domain.eligibility.enums.ReasonCode;
import java.time.Instant;
import java.util.List;

public record EligibilityResponse(
        long policyId,
        String title,
        AssessmentStatus result,
        Outcome region,
        ReasonCode rulesReason,
        List<ConditionOutcome> conditions,
        int profileRevision,
        Instant evaluatedAt) {

    public record Outcome(ConditionResult result, ReasonCode reason) {
    }

    public record ConditionOutcome(long conditionId, ConditionResult result, ReasonCode reason) {
    }
}
