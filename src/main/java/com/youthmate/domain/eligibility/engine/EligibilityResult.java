package com.youthmate.domain.eligibility.engine;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ConditionResult;
import com.youthmate.domain.eligibility.enums.ReasonCode;
import java.util.List;

public record EligibilityResult(
        AssessmentStatus status,
        Outcome region,
        ReasonCode rulesReason,
        List<ConditionOutcome> conditions) {

    public record Outcome(ConditionResult result, ReasonCode reason) {
    }

    public record ConditionOutcome(long conditionId, ConditionResult result, ReasonCode reason) {
    }
}
