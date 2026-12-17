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

    // 비교한 자격 조건이 하나도 없어 누구나 참여할 수 있는 정책(지역만 맞으면 충족)
    public boolean openToAll() {
        return status == AssessmentStatus.ELIGIBLE && conditions.isEmpty();
    }

    public record Outcome(ConditionResult result, ReasonCode reason) {
    }

    public record ConditionOutcome(long conditionId, ConditionResult result, ReasonCode reason) {
    }
}
