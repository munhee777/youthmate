package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ConditionAnswer;
import com.youthmate.domain.eligibility.enums.ConditionResult;
import com.youthmate.domain.eligibility.enums.QuestionKind;
import com.youthmate.domain.eligibility.enums.ReasonCode;
import com.youthmate.domain.eligibility.enums.SelfCheck;
import java.time.Instant;
import java.util.List;

// selfCheck는 본인 답변을 덧씌운 표시용 값이고, result와 조건별 결과는 답변과 상관없는 규칙 판정이다
public record EligibilityResponse(
        long policyId,
        String title,
        AssessmentStatus result,
        boolean openToAll,
        Outcome region,
        ReasonCode rulesReason,
        List<ConditionOutcome> conditions,
        int profileRevision,
        Instant evaluatedAt,
        SelfCheck selfCheck) {

    public record Outcome(ConditionResult result, ReasonCode reason) {
    }

    // questionKind·exclusion·userAnswer·displayText·sourceText는 판정이 확인 필요일 때 OTHER 조건에만 있다. exclusion이면 "해당 안 됨"이 충족 쪽
    // displayText는 질문으로 보이는 문장(AI로 다듬은 결과, 없으면 규칙 정리), sourceText는 원문 그대로
    public record ConditionOutcome(long conditionId, ConditionResult result, ReasonCode reason,
                                   QuestionKind questionKind, Boolean exclusion, ConditionAnswer userAnswer,
                                   String displayText, String sourceText) {
    }
}
