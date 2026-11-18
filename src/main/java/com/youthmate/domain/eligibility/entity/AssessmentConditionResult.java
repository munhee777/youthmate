package com.youthmate.domain.eligibility.entity;

import com.youthmate.domain.eligibility.engine.EligibilityResult.ConditionOutcome;
import com.youthmate.domain.eligibility.enums.ConditionResult;
import com.youthmate.domain.eligibility.enums.ReasonCode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "assessment_condition_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssessmentConditionResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_id")
    private EligibilityAssessment assessment;

    private Long eligibilityConditionId;

    @Enumerated(EnumType.STRING)
    private ConditionResult result;

    @Enumerated(EnumType.STRING)
    private ReasonCode reasonCode;

    static AssessmentConditionResult of(EligibilityAssessment assessment, ConditionOutcome outcome) {
        AssessmentConditionResult entity = new AssessmentConditionResult();
        entity.assessment = assessment;
        entity.eligibilityConditionId = outcome.conditionId();
        entity.update(outcome);
        return entity;
    }

    void update(ConditionOutcome outcome) {
        this.result = outcome.result();
        this.reasonCode = outcome.reason();
    }
}
