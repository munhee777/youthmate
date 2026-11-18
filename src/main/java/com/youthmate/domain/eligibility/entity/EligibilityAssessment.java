package com.youthmate.domain.eligibility.entity;

import com.youthmate.domain.eligibility.engine.EligibilityResult.ConditionOutcome;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "eligibility_assessments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // user·policy 모듈은 ID로만 참조
    private Long userId;

    private Long policyVersionId;

    private int profileRevision;

    @Enumerated(EnumType.STRING)
    private AssessmentStatus resultStatus;

    private Instant evaluatedAt;

    @OneToMany(mappedBy = "assessment", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AssessmentConditionResult> conditionResults = new ArrayList<>();

    public static EligibilityAssessment create(long userId, long policyVersionId, int profileRevision) {
        EligibilityAssessment assessment = new EligibilityAssessment();
        assessment.userId = userId;
        assessment.policyVersionId = policyVersionId;
        assessment.profileRevision = profileRevision;
        return assessment;
    }

    // 지우고 다시 넣으면 Hibernate가 INSERT를 DELETE보다 먼저 실행해 unique 제약에 걸리므로 제자리에서 갱신
    public void record(AssessmentStatus status, List<ConditionOutcome> outcomes, Instant now) {
        this.resultStatus = status;
        this.evaluatedAt = now;
        Map<Long, ConditionOutcome> byCondition = outcomes.stream()
                .collect(Collectors.toMap(ConditionOutcome::conditionId, Function.identity()));
        conditionResults.removeIf(existing -> !byCondition.containsKey(existing.getEligibilityConditionId()));
        for (AssessmentConditionResult existing : conditionResults) {
            existing.update(byCondition.remove(existing.getEligibilityConditionId()));
        }
        byCondition.values().forEach(outcome -> conditionResults.add(AssessmentConditionResult.of(this, outcome)));
    }
}
