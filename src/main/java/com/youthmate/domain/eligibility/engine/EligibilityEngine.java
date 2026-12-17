package com.youthmate.domain.eligibility.engine;

import static com.youthmate.domain.eligibility.enums.ConditionResult.FAILED;
import static com.youthmate.domain.eligibility.enums.ConditionResult.MANUAL_REVIEW;
import static com.youthmate.domain.eligibility.enums.ConditionResult.SATISFIED;
import static com.youthmate.domain.eligibility.enums.ConditionResult.UNKNOWN;

import com.youthmate.domain.eligibility.engine.Applicant.Answer;
import com.youthmate.domain.eligibility.engine.EligibilityResult.ConditionOutcome;
import com.youthmate.domain.eligibility.engine.EligibilityResult.Outcome;
import com.youthmate.domain.eligibility.engine.PolicyRules.Condition;
import com.youthmate.domain.eligibility.engine.PolicyRules.Group;
import com.youthmate.domain.eligibility.engine.PolicyRules.Node;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ReasonCode;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EligibilityEngine {

    private enum Truth { TRUE, FALSE, UNDETERMINED }

    private EligibilityEngine() {
    }

    public static EligibilityResult evaluate(Applicant applicant, PolicyRules rules, LocalDate evaluationDate) {
        return evaluateAssuming(applicant, rules, evaluationDate, Set.of());
    }

    // 사용자가 본인이 충족한다고 답한 조건을 충족으로 놓고 다시 평가한다(저장·표시용 판정은 evaluate)
    public static EligibilityResult evaluateAssuming(Applicant applicant, PolicyRules rules, LocalDate evaluationDate,
                                                     Set<Long> assumedSatisfied) {
        Outcome region = evaluateRegion(applicant, rules);
        List<ConditionOutcome> outcomes = new ArrayList<>();

        Truth rulesTruth;
        ReasonCode rulesReason = null;
        if (rules.root() == null) {
            rulesTruth = Truth.UNDETERMINED;
            rulesReason = ReasonCode.RULES_NOT_REGISTERED;
        } else {
            rulesTruth = evaluateNode(rules.root(), applicant, rules, evaluationDate, assumedSatisfied, outcomes);
        }

        Truth overall = and(List.of(toTruth(region), rulesTruth));
        AssessmentStatus status = switch (overall) {
            case TRUE -> AssessmentStatus.ELIGIBLE;
            case FALSE -> AssessmentStatus.INELIGIBLE;
            case UNDETERMINED -> AssessmentStatus.NEEDS_REVIEW;
        };
        return new EligibilityResult(status, region, rulesReason, List.copyOf(outcomes));
    }

    // 내 조건과 실제로 맞은 정도(목록 정렬용). 나이를 뺀 충족 조건 하나에 2점, 대상 지역을 따로 정한 정책이 내 지역에 맞으면 1점
    public static int relevance(PolicyRules rules, EligibilityResult result) {
        Map<Long, EligibilityAttribute> attributes = new HashMap<>();
        collectAttributes(rules.root(), attributes);
        long matched = result.conditions().stream()
                .filter(c -> c.result() == SATISFIED && attributes.get(c.conditionId()) != EligibilityAttribute.AGE)
                .count();
        boolean regionTargeted = rules.regionScope() == RegionScopeType.INCLUDED_REGIONS && result.region().result() == SATISFIED;
        return (int) matched * 2 + (regionTargeted ? 1 : 0);
    }

    private static void collectAttributes(Node node, Map<Long, EligibilityAttribute> attributes) {
        if (node instanceof Condition condition) {
            attributes.put(condition.id(), condition.attribute());
        } else if (node instanceof Group group) {
            group.children().forEach(child -> collectAttributes(child, attributes));
        }
    }

    private static Outcome evaluateRegion(Applicant applicant, PolicyRules rules) {
        boolean targeted = rules.targetRegionIds().contains(applicant.residenceRegionId())
                || rules.targetRegionIds().contains(applicant.residenceSidoId());
        return switch (rules.regionScope()) {
            case NATIONWIDE -> new Outcome(SATISFIED, ReasonCode.MATCHED);
            case UNSPECIFIED -> new Outcome(MANUAL_REVIEW, ReasonCode.REGION_SCOPE_UNSPECIFIED);
            case INCLUDED_REGIONS -> targeted
                    ? new Outcome(SATISFIED, ReasonCode.MATCHED)
                    : new Outcome(FAILED, ReasonCode.REGION_NOT_TARGETED);
            case EXCLUDED_REGIONS -> targeted
                    ? new Outcome(FAILED, ReasonCode.REGION_EXCLUDED)
                    : new Outcome(SATISFIED, ReasonCode.MATCHED);
        };
    }

    private static Truth evaluateNode(Node node, Applicant applicant, PolicyRules rules, LocalDate evaluationDate,
                                      Set<Long> assumedSatisfied, List<ConditionOutcome> outcomes) {
        if (node instanceof Condition condition) {
            Outcome outcome = assumedSatisfied.contains(condition.id())
                    ? new Outcome(SATISFIED, ReasonCode.MATCHED)
                    : evaluateCondition(condition, applicant, rules, evaluationDate);
            outcomes.add(new ConditionOutcome(condition.id(), outcome.result(), outcome.reason()));
            return toTruth(outcome);
        }
        Group group = (Group) node;
        // 빈 AND 루트는 "자격 조건 없음"이 확인된 정책(수집 시 모두 제한없음)
        if (group.children().isEmpty()) {
            return group.operator() == LogicalOperator.AND ? Truth.TRUE : Truth.UNDETERMINED;
        }
        // 모든 조건의 결과를 기록하기 위해 단락 평가하지 않는다. 다만 OR가 충족이면 충족하지 못한 대안은
        // 판정에 쓰이지 않으므로 기록하지 않는다(예: 미취업자 규칙이 충족인데 같은 뜻의 원문 대안이 확인 필요로 남는 것)
        List<List<ConditionOutcome>> childOutcomes = new ArrayList<>();
        List<Truth> results = new ArrayList<>();
        for (Node child : group.children()) {
            List<ConditionOutcome> own = new ArrayList<>();
            results.add(evaluateNode(child, applicant, rules, evaluationDate, assumedSatisfied, own));
            childOutcomes.add(own);
        }
        boolean isOr = group.operator() == LogicalOperator.OR;
        Truth truth = isOr ? or(results) : and(results);
        for (int i = 0; i < results.size(); i++) {
            if (!(isOr && truth == Truth.TRUE) || results.get(i) == Truth.TRUE) {
                outcomes.addAll(childOutcomes.get(i));
            }
        }
        return truth;
    }

    private static Outcome evaluateCondition(Condition c, Applicant applicant, PolicyRules rules,
                                             LocalDate evaluationDate) {
        if (c.manualReviewRequired()) {
            return new Outcome(MANUAL_REVIEW, ReasonCode.MANUAL_REVIEW_REQUIRED);
        }
        return switch (c.attribute()) {
            case AGE -> evaluateAge(c, applicant, rules, evaluationDate);
            case EMPLOYMENT_STATUS -> evaluateEmployment(c, applicant);
            case EDUCATION_LEVEL -> evaluateCode(c, applicant.educationLevel());
            case MARITAL_STATUS -> evaluateCode(c, applicant.marriage());
            case GENDER -> evaluateCode(c, applicant.gender());
            case SPECIAL_TARGET -> evaluateSpecialTarget(c, applicant);
            case PERSONAL_ANNUAL_INCOME -> evaluateIncome(c, applicant.personalIncome(), evaluationDate);
            case HOUSEHOLD_ANNUAL_INCOME -> evaluateIncome(c, applicant.householdIncome(), evaluationDate);
            case HOUSEHOLD_SIZE -> applicant.householdSize().provided()
                    ? compare(c, applicant.householdSize().value())
                    : new Outcome(UNKNOWN, ReasonCode.PROFILE_VALUE_MISSING);
            case OTHER -> new Outcome(MANUAL_REVIEW, ReasonCode.MANUAL_REVIEW_REQUIRED);
        };
    }

    private static Outcome evaluateAge(Condition c, Applicant applicant, PolicyRules rules, LocalDate evaluationDate) {
        if (rules.ageConflict()) {
            return new Outcome(MANUAL_REVIEW, ReasonCode.SOURCE_CONFLICT);
        }
        if (c.referenceDateRule() == null || c.referenceDateRule() == ReferenceDateRule.UNSPECIFIED) {
            return new Outcome(MANUAL_REVIEW, ReasonCode.REFERENCE_DATE_UNSPECIFIED);
        }
        if (c.referenceDateRule() == ReferenceDateRule.EVALUATION_DATE_WITH_MARGIN) {
            return compareWithMargin(c, Period.between(applicant.dateOfBirth(), evaluationDate).getYears());
        }
        LocalDate referenceDate = switch (c.referenceDateRule()) {
            case EVALUATION_DATE, EVALUATION_DATE_WITH_MARGIN -> evaluationDate;
            case FIXED_DATE -> c.referenceDate();
            case APPLICATION_START_DATE -> rules.applicationStartDate();
            case APPLICATION_END_DATE -> rules.applicationEndDate();
            case UNSPECIFIED -> null;
        };
        // 상시 모집인데 마감일 기준처럼 참조할 날짜가 없는 경우
        if (referenceDate == null) {
            return new Outcome(MANUAL_REVIEW, ReasonCode.REFERENCE_DATE_MISSING);
        }
        long age = Period.between(applicant.dateOfBirth(), referenceDate).getYears();
        return compare(c, age);
    }

    // 기준일이 1년 안쪽 어디든 될 수 있으므로, 한 살 차이로 벗어난 경우는 확정하지 않는다
    private static Outcome compareWithMargin(Condition c, long age) {
        Outcome exact = compare(c, age);
        if (exact.result() == SATISFIED) {
            return exact;
        }
        boolean nearBoundary = compare(c, age - 1).result() == SATISFIED
                || compare(c, age + 1).result() == SATISFIED;
        return nearBoundary ? new Outcome(MANUAL_REVIEW, ReasonCode.AGE_NEAR_BOUNDARY) : exact;
    }

    // 대표 상태에 겹칠 수 있는 추가 항목 코드(EmploymentExtra와 같은 값)
    private static final Set<String> EMPLOYMENT_EXTRA_CODES =
            Set.of("FREELANCER", "DAILY_WORKER", "SHORT_TERM_WORKER", "FOUNDER", "FARMER");

    // 대표 상태 + 추가 항목의 집합이 정책 코드와 겹치면 충족. 추가 항목에 답하지 않았다면 그 코드는 미충족으로 단정하지 않는다
    private static Outcome evaluateEmployment(Condition c, Applicant applicant) {
        String primary = "UNKNOWN".equals(applicant.employmentStatus()) ? null : applicant.employmentStatus();
        boolean matched = (primary != null && c.codes().contains(primary))
                || applicant.employmentExtras().stream().anyMatch(c.codes()::contains);
        if (matched) {
            return new Outcome(SATISFIED, ReasonCode.MATCHED);
        }
        if (primary == null
                || (!applicant.employmentExtrasAnswered() && c.codes().stream().anyMatch(EMPLOYMENT_EXTRA_CODES::contains))) {
            return new Outcome(UNKNOWN, ReasonCode.PROFILE_VALUE_MISSING);
        }
        return new Outcome(FAILED, ReasonCode.NOT_ALLOWED_VALUE);
    }

    // 답했으면 고른 항목이 정책 코드와 겹칠 때만 충족. 답하지 않았다면 미충족으로 단정하지 않는다
    private static Outcome evaluateSpecialTarget(Condition c, Applicant applicant) {
        if (applicant.specialTargets().stream().anyMatch(c.codes()::contains)) {
            return new Outcome(SATISFIED, ReasonCode.MATCHED);
        }
        if (!applicant.specialTargetsAnswered()) {
            return new Outcome(UNKNOWN, ReasonCode.PROFILE_VALUE_MISSING);
        }
        return new Outcome(FAILED, ReasonCode.NOT_ALLOWED_VALUE);
    }

    // 코드 목록 속성. null은 미입력·모름·응답 거부
    private static Outcome evaluateCode(Condition c, String value) {
        if (value == null) {
            return new Outcome(UNKNOWN, ReasonCode.PROFILE_VALUE_MISSING);
        }
        return c.codes().contains(value)
                ? new Outcome(SATISFIED, ReasonCode.MATCHED)
                : new Outcome(FAILED, ReasonCode.NOT_ALLOWED_VALUE);
    }

    private static Outcome evaluateIncome(Condition c, Answer income, LocalDate evaluationDate) {
        if (!income.provided()) {
            return new Outcome(UNKNOWN, ReasonCode.PROFILE_VALUE_MISSING);
        }
        if (income.referenceYear() < evaluationDate.getYear() - 1) {
            return new Outcome(UNKNOWN, ReasonCode.PROFILE_INCOME_OUTDATED);
        }
        return compare(c, income.value());
    }

    private static Outcome compare(Condition c, long actual) {
        ReasonCode failure = switch (c.operator()) {
            case EQ -> actual == c.value() ? null : ReasonCode.NOT_EQUAL;
            case GTE -> actual >= c.value() ? null : ReasonCode.BELOW_MIN;
            case LTE -> actual <= c.value() ? null : ReasonCode.ABOVE_MAX;
            case BETWEEN -> actual < c.value() ? ReasonCode.BELOW_MIN
                    : actual > c.valueUpper() ? ReasonCode.ABOVE_MAX : null;
            case IN -> ReasonCode.NOT_ALLOWED_VALUE;
        };
        return failure == null ? new Outcome(SATISFIED, ReasonCode.MATCHED) : new Outcome(FAILED, failure);
    }

    private static Truth toTruth(Outcome outcome) {
        return switch (outcome.result()) {
            case SATISFIED -> Truth.TRUE;
            case FAILED -> Truth.FALSE;
            case UNKNOWN, MANUAL_REVIEW -> Truth.UNDETERMINED;
        };
    }

    private static Truth and(List<Truth> values) {
        if (values.contains(Truth.FALSE)) {
            return Truth.FALSE;
        }
        return values.stream().allMatch(v -> v == Truth.TRUE) ? Truth.TRUE : Truth.UNDETERMINED;
    }

    private static Truth or(List<Truth> values) {
        if (values.contains(Truth.TRUE)) {
            return Truth.TRUE;
        }
        return values.stream().allMatch(v -> v == Truth.FALSE) ? Truth.FALSE : Truth.UNDETERMINED;
    }
}
