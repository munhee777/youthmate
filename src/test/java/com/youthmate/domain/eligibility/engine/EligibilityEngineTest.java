package com.youthmate.domain.eligibility.engine;

import static com.youthmate.domain.eligibility.enums.AssessmentStatus.ELIGIBLE;
import static com.youthmate.domain.eligibility.enums.AssessmentStatus.INELIGIBLE;
import static com.youthmate.domain.eligibility.enums.AssessmentStatus.NEEDS_REVIEW;
import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.eligibility.engine.Applicant.Answer;
import com.youthmate.domain.eligibility.engine.EligibilityResult.ConditionOutcome;
import com.youthmate.domain.eligibility.engine.PolicyRules.Condition;
import com.youthmate.domain.eligibility.engine.PolicyRules.Group;
import com.youthmate.domain.eligibility.engine.PolicyRules.Node;
import com.youthmate.domain.eligibility.enums.ConditionResult;
import com.youthmate.domain.eligibility.enums.ReasonCode;
import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class EligibilityEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 18);
    private static final long GWANGJIN = 100L;
    private static final long SEOUL = 10L;
    private static final long GYEONGGI = 20L;

    private long nextId = 1;

    @Nested
    class 지역 {

        @Test
        void 전국은_충족() {
            assertThat(evaluate(applicant(), rules(RegionScopeType.NATIONWIDE, Set.of(), alwaysTrue())).status())
                    .isEqualTo(ELIGIBLE);
        }

        @Test
        void 상위_시도를_대상으로_하면_시군구_거주자도_충족() {
            assertThat(evaluate(applicant(), rules(RegionScopeType.INCLUDED_REGIONS, Set.of(SEOUL), alwaysTrue())).status())
                    .isEqualTo(ELIGIBLE);
        }

        @Test
        void 대상_지역이_아니면_미충족() {
            EligibilityResult result = evaluate(applicant(),
                    rules(RegionScopeType.INCLUDED_REGIONS, Set.of(GYEONGGI), alwaysTrue()));
            assertThat(result.status()).isEqualTo(INELIGIBLE);
            assertThat(result.region().reason()).isEqualTo(ReasonCode.REGION_NOT_TARGETED);
        }

        @Test
        void 제외_지역에_살면_미충족() {
            assertThat(evaluate(applicant(), rules(RegionScopeType.EXCLUDED_REGIONS, Set.of(GWANGJIN), alwaysTrue())).status())
                    .isEqualTo(INELIGIBLE);
        }

        @Test
        void 지역_정보가_없으면_확인_필요() {
            assertThat(evaluate(applicant(), rules(RegionScopeType.UNSPECIFIED, Set.of(), alwaysTrue())).status())
                    .isEqualTo(NEEDS_REVIEW);
        }
    }

    @Nested
    class 나이 {

        @Test
        void 출처마다_나이가_다르면_맞든_틀리든_확인_필요() {
            Group rule = and(age(ComparisonOperator.BETWEEN, 19, 34, ReferenceDateRule.EVALUATION_DATE, null));
            PolicyRules conflicted = new PolicyRules(RegionScopeType.NATIONWIDE, Set.of(), null, null, rule, true);

            for (LocalDate birth : List.of(LocalDate.of(2000, 1, 1), LocalDate.of(1970, 1, 1))) {
                EligibilityResult result = evaluate(applicant(birth), conflicted);
                assertThat(result.status()).isEqualTo(NEEDS_REVIEW);
                assertThat(result.conditions()).extracting(ConditionOutcome::reason)
                        .containsExactly(ReasonCode.SOURCE_CONFLICT);
            }
        }

        @Test
        void 만_나이로_경계값을_포함해_비교한다() {
            Applicant turns34Today = applicant(LocalDate.of(1992, 11, 18));
            Applicant turns35Today = applicant(LocalDate.of(1991, 11, 18));
            Applicant turns35Tomorrow = applicant(LocalDate.of(1991, 11, 19));
            Group rule = and(age(ComparisonOperator.BETWEEN, 19, 34, ReferenceDateRule.EVALUATION_DATE, null));

            assertThat(evaluate(turns34Today, nationwide(rule)).status()).isEqualTo(ELIGIBLE);
            assertThat(evaluate(turns35Tomorrow, nationwide(rule)).status()).isEqualTo(ELIGIBLE);
            EligibilityResult over = evaluate(turns35Today, nationwide(rule));
            assertThat(over.status()).isEqualTo(INELIGIBLE);
            assertThat(over.conditions().getFirst().reason()).isEqualTo(ReasonCode.ABOVE_MAX);
        }

        @Test
        void 기준일을_모르면_오늘_나이로_보되_경계_한_살은_확인_필요() {
            Group rule = and(age(ComparisonOperator.BETWEEN, 19, 39, ReferenceDateRule.EVALUATION_DATE_WITH_MARGIN, null));

            assertThat(evaluate(applicant(LocalDate.of(1990, 1, 1)), nationwide(rule)).status()).isEqualTo(ELIGIBLE);
            EligibilityResult turned40 = evaluate(applicant(LocalDate.of(1986, 11, 1)), nationwide(rule));
            assertThat(turned40.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(turned40)).isEqualTo(ReasonCode.AGE_NEAR_BOUNDARY);
            assertThat(evaluate(applicant(LocalDate.of(2008, 1, 1)), nationwide(rule)).status())
                    .isEqualTo(NEEDS_REVIEW);
            EligibilityResult age41 = evaluate(applicant(LocalDate.of(1985, 11, 1)), nationwide(rule));
            assertThat(age41.status()).isEqualTo(INELIGIBLE);
            assertThat(conditionReason(age41)).isEqualTo(ReasonCode.ABOVE_MAX);
        }

        @Test
        void 조건이_없는_AND_루트는_충족이고_빈_OR는_확인_필요() {
            assertThat(evaluate(applicant(), nationwide(and())).status()).isEqualTo(ELIGIBLE);
            assertThat(evaluate(applicant(), nationwide(and(or()))).status()).isEqualTo(NEEDS_REVIEW);
        }

        @Test
        void 정해진_날짜를_기준으로_계산할_수_있다() {
            Group rule = and(age(ComparisonOperator.EQ, 24, null, ReferenceDateRule.FIXED_DATE, LocalDate.of(2026, 1, 1)));
            assertThat(evaluate(applicant(LocalDate.of(2001, 6, 1)), nationwide(rule)).status()).isEqualTo(ELIGIBLE);
            assertThat(evaluate(applicant(LocalDate.of(2002, 6, 1)), nationwide(rule)).status()).isEqualTo(INELIGIBLE);
        }

        @Test
        void 기준일이_불명확하거나_참조할_날짜가_없으면_수동_확인() {
            Group unspecified = and(age(ComparisonOperator.LTE, 34, null, ReferenceDateRule.UNSPECIFIED, null));
            Group noEndDate = and(age(ComparisonOperator.LTE, 34, null, ReferenceDateRule.APPLICATION_END_DATE, null));

            assertThat(conditionReason(evaluate(applicant(), nationwide(unspecified))))
                    .isEqualTo(ReasonCode.REFERENCE_DATE_UNSPECIFIED);
            EligibilityResult result = evaluate(applicant(), nationwide(noEndDate));
            assertThat(result.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(result)).isEqualTo(ReasonCode.REFERENCE_DATE_MISSING);
        }
    }

    @Nested
    class 취업_상태와_소득 {

        @Test
        void 허용된_취업_상태면_충족_아니면_미충족_모름이면_확인_필요() {
            Group rule = and(employment("JOB_SEEKING"));
            assertThat(evaluate(applicant("JOB_SEEKING"), nationwide(rule)).status()).isEqualTo(ELIGIBLE);
            assertThat(evaluate(applicant("EMPLOYED"), nationwide(rule)).status()).isEqualTo(INELIGIBLE);
            assertThat(evaluate(applicant("UNKNOWN"), nationwide(rule)).status()).isEqualTo(NEEDS_REVIEW);
        }

        @Test
        void 학력과_혼인은_목록에_있으면_충족_없으면_미충족_미입력이면_확인_필요() {
            Group rule = and(code(EligibilityAttribute.EDUCATION_LEVEL, "UNIVERSITY_ENROLLED"),
                    code(EligibilityAttribute.MARITAL_STATUS, "SINGLE"));
            assertThat(evaluate(withEducationAndMarriage("UNIVERSITY_ENROLLED", "SINGLE"), nationwide(rule)).status())
                    .isEqualTo(ELIGIBLE);
            assertThat(evaluate(withEducationAndMarriage("UNIVERSITY_GRADUATE", "SINGLE"), nationwide(rule)).status())
                    .isEqualTo(INELIGIBLE);
            EligibilityResult missing = evaluate(withEducationAndMarriage(null, "SINGLE"), nationwide(rule));
            assertThat(missing.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(missing)).isEqualTo(ReasonCode.PROFILE_VALUE_MISSING);
        }

        @Test
        void 추가_취업_항목은_대표_상태와_합쳐_판정하고_답하지_않았으면_미충족으로_단정하지_않는다() {
            Group founderOnly = and(code(EligibilityAttribute.EMPLOYMENT_STATUS, "FOUNDER"));
            // 대표 상태가 달라도 추가 항목이 겹치면 충족
            assertThat(evaluate(withEmployment("EMPLOYED", Set.of("FOUNDER"), true), nationwide(founderOnly)).status())
                    .isEqualTo(ELIGIBLE);
            // 답했고(해당 없음 포함) 겹치지 않으면 미충족
            assertThat(evaluate(withEmployment("EMPLOYED", Set.of(), true), nationwide(founderOnly)).status())
                    .isEqualTo(INELIGIBLE);
            assertThat(evaluate(withEmployment("EMPLOYED", Set.of("FARMER"), true), nationwide(founderOnly)).status())
                    .isEqualTo(INELIGIBLE);
            // 답하지 않았으면 창업 준비 중일 수 있으니 확인 필요
            EligibilityResult unanswered = evaluate(withEmployment("EMPLOYED", Set.of(), false), nationwide(founderOnly));
            assertThat(unanswered.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(unanswered)).isEqualTo(ReasonCode.PROFILE_VALUE_MISSING);

            // 추가 코드가 없는 정책은 답하지 않아도 지금처럼 미충족
            Group employedOnly = and(code(EligibilityAttribute.EMPLOYMENT_STATUS, "EMPLOYED"));
            assertThat(evaluate(withEmployment("JOB_SEEKING", Set.of(), false), nationwide(employedOnly)).status())
                    .isEqualTo(INELIGIBLE);
            // 재직 또는 창업: 대표 상태가 재직이면 충족, 구직이고 답하지 않았으면 확인 필요
            Group employedOrFounder = and(code(EligibilityAttribute.EMPLOYMENT_STATUS, "EMPLOYED", "FOUNDER"));
            assertThat(evaluate(withEmployment("EMPLOYED", Set.of(), false), nationwide(employedOrFounder)).status())
                    .isEqualTo(ELIGIBLE);
            assertThat(evaluate(withEmployment("JOB_SEEKING", Set.of(), false), nationwide(employedOrFounder)).status())
                    .isEqualTo(NEEDS_REVIEW);
            // 대표 상태를 모르면 추가 항목이 겹칠 때만 판정할 수 있다
            assertThat(evaluate(withEmployment("UNKNOWN", Set.of("FOUNDER"), true), nationwide(founderOnly)).status())
                    .isEqualTo(ELIGIBLE);
            assertThat(evaluate(withEmployment("UNKNOWN", Set.of(), true), nationwide(founderOnly)).status())
                    .isEqualTo(NEEDS_REVIEW);
        }

        @Test
        void 성별은_목록에_있으면_충족_다르면_미충족_미입력이면_확인_필요() {
            Group femaleOnly = and(code(EligibilityAttribute.GENDER, "FEMALE"));
            assertThat(evaluate(withGender("FEMALE"), nationwide(femaleOnly)).status()).isEqualTo(ELIGIBLE);
            assertThat(evaluate(withGender("MALE"), nationwide(femaleOnly)).status()).isEqualTo(INELIGIBLE);
            // 답하지 않음·미응답은 불리하게 판정하지 않는다
            EligibilityResult missing = evaluate(withGender(null), nationwide(femaleOnly));
            assertThat(missing.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(missing)).isEqualTo(ReasonCode.PROFILE_VALUE_MISSING);
        }

        @Test
        void 특화_대상은_답했고_겹치면_충족_안_겹치면_미충족_답하지_않았으면_확인_필요() {
            Group sme = and(code(EligibilityAttribute.SPECIAL_TARGET, "SME_EMPLOYEE"));
            assertThat(evaluate(withSpecialTargets(Set.of("SME_EMPLOYEE", "SOLDIER"), true), nationwide(sme)).status())
                    .isEqualTo(ELIGIBLE);
            assertThat(evaluate(withSpecialTargets(Set.of("SOLDIER"), true), nationwide(sme)).status())
                    .isEqualTo(INELIGIBLE);
            assertThat(evaluate(withSpecialTargets(Set.of(), true), nationwide(sme)).status()).isEqualTo(INELIGIBLE);
            // 미응답·답하지 않음은 불리하게 판정하지 않는다
            EligibilityResult missing = evaluate(withSpecialTargets(Set.of(), false), nationwide(sme));
            assertThat(missing.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(missing)).isEqualTo(ReasonCode.PROFILE_VALUE_MISSING);
        }

        @Test
        void 특화_대상_OR_원문_그룹은_해당자만_충족이고_나머지는_미충족이_아닌_확인_필요() {
            Group rule = and(or(code(EligibilityAttribute.SPECIAL_TARGET, "SME_EMPLOYEE", "SOLDIER"), other()));
            assertThat(evaluate(withSpecialTargets(Set.of("SOLDIER"), true), nationwide(rule)).status())
                    .isEqualTo(ELIGIBLE);
            assertThat(evaluate(withSpecialTargets(Set.of(), true), nationwide(rule)).status())
                    .isEqualTo(NEEDS_REVIEW);
            assertThat(evaluate(withSpecialTargets(Set.of(), false), nationwide(rule)).status())
                    .isEqualTo(NEEDS_REVIEW);
        }

        @Test
        void 대졸_대상에서_석박사는_이웃_규칙으로_확인_필요() {
            Group rule = and(or(code(EligibilityAttribute.EDUCATION_LEVEL, "UNIVERSITY_GRADUATE"),
                    and(code(EligibilityAttribute.EDUCATION_LEVEL, "GRADUATE_SCHOOL", "OTHER"), other())));
            assertThat(evaluate(withEducationAndMarriage("GRADUATE_SCHOOL", null), nationwide(rule)).status())
                    .isEqualTo(NEEDS_REVIEW);
            assertThat(evaluate(withEducationAndMarriage("HIGH_SCHOOL_GRADUATE", null), nationwide(rule)).status())
                    .isEqualTo(INELIGIBLE);
        }

        @Test
        void 소득을_입력하지_않았으면_확인_필요() {
            Group rule = and(number(EligibilityAttribute.PERSONAL_ANNUAL_INCOME, ComparisonOperator.LTE, 75_000_000));
            EligibilityResult result = evaluate(withIncome(Answer.MISSING), nationwide(rule));
            assertThat(result.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(result)).isEqualTo(ReasonCode.PROFILE_VALUE_MISSING);
        }

        @Test
        void 전년도보다_오래된_소득은_확인_필요() {
            Group rule = and(number(EligibilityAttribute.PERSONAL_ANNUAL_INCOME, ComparisonOperator.LTE, 75_000_000));
            assertThat(evaluate(withIncome(new Answer(true, 30_000_000L, 2025)), nationwide(rule)).status())
                    .isEqualTo(ELIGIBLE);
            EligibilityResult outdated = evaluate(withIncome(new Answer(true, 30_000_000L, 2024)), nationwide(rule));
            assertThat(outdated.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(outdated)).isEqualTo(ReasonCode.PROFILE_INCOME_OUTDATED);
        }

        @Test
        void 소득이_상한을_넘으면_미충족() {
            Group rule = and(number(EligibilityAttribute.PERSONAL_ANNUAL_INCOME, ComparisonOperator.LTE, 50_000_000));
            EligibilityResult result = evaluate(withIncome(new Answer(true, 50_000_001L, 2026)), nationwide(rule));
            assertThat(result.status()).isEqualTo(INELIGIBLE);
            assertThat(conditionReason(result)).isEqualTo(ReasonCode.ABOVE_MAX);
        }
    }

    @Nested
    class 집계 {

        @Test
        void OR는_대안_하나가_충족되면_충족() {
            Group rule = and(or(employment("JOB_SEEKING"), other()));
            assertThat(evaluate(applicant("JOB_SEEKING"), nationwide(rule)).status()).isEqualTo(ELIGIBLE);
        }

        @Test
        void 졸업예정자처럼_코드_조건은_실패해도_OTHER_대안이_있으면_확인_필요() {
            Group rule = and(age(ComparisonOperator.BETWEEN, 15, 34, ReferenceDateRule.EVALUATION_DATE, null),
                    or(employment("JOB_SEEKING"), other()));
            assertThat(evaluate(applicant("STUDENT"), nationwide(rule)).status()).isEqualTo(NEEDS_REVIEW);
        }

        @Test
        void AND에서_확실한_실패가_있으면_수동_확인이_있어도_미충족() {
            Group rule = and(age(ComparisonOperator.BETWEEN, 19, 34, ReferenceDateRule.EVALUATION_DATE, null), other());
            assertThat(evaluate(applicant(LocalDate.of(1980, 1, 1)), nationwide(rule)).status()).isEqualTo(INELIGIBLE);
        }

        @Test
        void OR의_모든_대안이_실패하면_미충족() {
            Group rule = and(or(employment("JOB_SEEKING"), employment("STUDENT")));
            assertThat(evaluate(applicant("EMPLOYED"), nationwide(rule)).status()).isEqualTo(INELIGIBLE);
        }

        @Test
        void 조건이_등록되지_않았으면_확인_필요_지역이_실패하면_미충족() {
            EligibilityResult noRules = evaluate(applicant(), rules(RegionScopeType.NATIONWIDE, Set.of(), null));
            assertThat(noRules.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(noRules.rulesReason()).isEqualTo(ReasonCode.RULES_NOT_REGISTERED);
            assertThat(evaluate(applicant(), rules(RegionScopeType.INCLUDED_REGIONS, Set.of(GYEONGGI), null)).status())
                    .isEqualTo(INELIGIBLE);
        }

        @Test
        void 수동_검토_표시가_있는_조건은_값과_무관하게_수동_확인() {
            Condition flagged = new Condition(nextId++, EligibilityAttribute.AGE, ComparisonOperator.LTE, 99L, null,
                    Set.of(), ReferenceDateRule.EVALUATION_DATE, null, true);
            EligibilityResult result = evaluate(applicant(), nationwide(and(flagged)));
            assertThat(result.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(conditionReason(result)).isEqualTo(ReasonCode.MANUAL_REVIEW_REQUIRED);
        }

        @Test
        void 결과가_이미_정해져도_모든_조건의_결과를_기록한다() {
            Group rule = and(employment("STUDENT"), other(), number(EligibilityAttribute.HOUSEHOLD_SIZE,
                    ComparisonOperator.GTE, 1));
            EligibilityResult result = evaluate(applicant("EMPLOYED"), nationwide(rule));
            assertThat(result.conditions()).extracting(ConditionOutcome::result)
                    .containsExactly(ConditionResult.FAILED, ConditionResult.MANUAL_REVIEW, ConditionResult.UNKNOWN);
        }

        @Test
        void OR가_충족이면_충족하지_못한_대안의_결과는_기록하지_않는다() {
            Group rule = and(or(employment("JOB_SEEKING", "STUDENT"), and(employment("OTHER"), other())));
            EligibilityResult result = evaluate(applicant("JOB_SEEKING"), nationwide(rule));
            assertThat(result.status()).isEqualTo(ELIGIBLE);
            assertThat(result.conditions()).extracting(ConditionOutcome::result)
                    .containsExactly(ConditionResult.SATISFIED);
        }

        @Test
        void OR에_충족한_대안이_없으면_원문_대안의_결과도_기록한다() {
            Group rule = and(or(employment("JOB_SEEKING", "STUDENT"), and(employment("OTHER"), other())));
            EligibilityResult result = evaluate(applicant("OTHER"), nationwide(rule));
            assertThat(result.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(result.conditions()).extracting(ConditionOutcome::result)
                    .containsExactly(ConditionResult.FAILED, ConditionResult.SATISFIED, ConditionResult.MANUAL_REVIEW);
        }

        @Test
        void 비교할_조건이_하나도_없으면_누구나_참여할_수_있는_정책이고_나이만_봐도_그렇지_않다() {
            assertThat(evaluate(applicant(), nationwide(and())).openToAll()).isTrue();
            assertThat(evaluate(applicant(), nationwide(alwaysTrue())).openToAll()).isFalse();
            assertThat(evaluate(applicant("EMPLOYED"), nationwide(and(employment("STUDENT")))).openToAll()).isFalse();
        }

        @Test
        void 관련도는_나이를_뺀_충족_조건당_2점이고_내_지역만_대상인_정책이면_1점을_더한다() {
            Group rule = and(age(ComparisonOperator.GTE, 0, null, ReferenceDateRule.EVALUATION_DATE, null),
                    employment("JOB_SEEKING"), employment("EMPLOYED"));
            PolicyRules nationwide = nationwide(rule);
            PolicyRules seoulOnly = rules(RegionScopeType.INCLUDED_REGIONS, Set.of(SEOUL), rule);

            // 나이(충족)와 취업 상태 하나만 맞고 하나는 틀리다
            assertThat(EligibilityEngine.relevance(nationwide, evaluate(applicant(), nationwide))).isEqualTo(2);
            assertThat(EligibilityEngine.relevance(seoulOnly, evaluate(applicant(), seoulOnly))).isEqualTo(3);
            assertThat(EligibilityEngine.relevance(nationwide(and()), evaluate(applicant(), nationwide(and())))).isZero();
        }
    }

    @Nested
    class 본인_확인_가정 {

        @Test
        void AND의_원문_조건을_모두_충족으로_놓으면_충족이고_기존_평가는_그대로다() {
            Condition first = other();
            Condition second = other();
            PolicyRules rules = nationwide(and(alwaysTrue(), first, second));

            assertThat(assuming(rules, Set.of(first.id())).status()).isEqualTo(NEEDS_REVIEW);
            assertThat(assuming(rules, Set.of(first.id(), second.id())).status()).isEqualTo(ELIGIBLE);
            EligibilityResult plain = evaluate(applicant(), rules);
            assertThat(plain.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(plain.conditions()).extracting(ConditionOutcome::result)
                    .containsExactly(ConditionResult.SATISFIED, ConditionResult.MANUAL_REVIEW, ConditionResult.MANUAL_REVIEW);
        }

        @Test
        void OR는_원문_대안_하나만_충족으로_놓아도_충족() {
            Condition alternative = other();
            PolicyRules rules = nationwide(and(or(employment("JOB_SEEKING"), alternative)));
            assertThat(assuming(rules, Set.of(alternative.id())).status()).isEqualTo(ELIGIBLE);
        }

        @Test
        void 다른_구조화_조건이_실패하면_확인한_조건이_있어도_충족이_아니다() {
            Condition confirmed = other();
            PolicyRules rules = nationwide(and(employment("JOB_SEEKING"), confirmed));
            EligibilityResult result = EligibilityEngine.evaluateAssuming(applicant("STUDENT"), rules, TODAY,
                    Set.of(confirmed.id()));
            assertThat(result.status()).isEqualTo(INELIGIBLE);
        }
    }

    private EligibilityResult assuming(PolicyRules rules, Set<Long> confirmed) {
        return EligibilityEngine.evaluateAssuming(applicant(), rules, TODAY, confirmed);
    }

    private EligibilityResult evaluate(Applicant applicant, PolicyRules rules) {
        return EligibilityEngine.evaluate(applicant, rules, TODAY);
    }

    private static ReasonCode conditionReason(EligibilityResult result) {
        return result.conditions().getFirst().reason();
    }

    private static Applicant applicant() {
        return applicant(LocalDate.of(2000, 1, 1));
    }

    private static Applicant applicant(LocalDate dateOfBirth) {
        return new Applicant(dateOfBirth, GWANGJIN, SEOUL, "JOB_SEEKING", Answer.MISSING, Answer.MISSING, Answer.MISSING,
                null, null, null, Set.of(), false, Set.of(), false);
    }

    private static Applicant applicant(String employmentStatus) {
        return new Applicant(LocalDate.of(2000, 1, 1), GWANGJIN, SEOUL, employmentStatus,
                Answer.MISSING, Answer.MISSING, Answer.MISSING, null, null, null, Set.of(), false, Set.of(), false);
    }

    private static Applicant withEducationAndMarriage(String educationLevel, String marriage) {
        return new Applicant(LocalDate.of(2000, 1, 1), GWANGJIN, SEOUL, "JOB_SEEKING",
                Answer.MISSING, Answer.MISSING, Answer.MISSING, educationLevel, marriage, null, Set.of(), false, Set.of(), false);
    }

    private static Applicant withGender(String gender) {
        return new Applicant(LocalDate.of(2000, 1, 1), GWANGJIN, SEOUL, "JOB_SEEKING",
                Answer.MISSING, Answer.MISSING, Answer.MISSING, null, null, gender, Set.of(), false, Set.of(), false);
    }

    private static Applicant withEmployment(String primary, Set<String> extras, boolean extrasAnswered) {
        return new Applicant(LocalDate.of(2000, 1, 1), GWANGJIN, SEOUL, primary,
                Answer.MISSING, Answer.MISSING, Answer.MISSING, null, null, null, extras, extrasAnswered, Set.of(), false);
    }

    private static Applicant withSpecialTargets(Set<String> targets, boolean answered) {
        return new Applicant(LocalDate.of(2000, 1, 1), GWANGJIN, SEOUL, "JOB_SEEKING",
                Answer.MISSING, Answer.MISSING, Answer.MISSING, null, null, null, Set.of(), false, targets, answered);
    }

    private static Applicant withIncome(Answer income) {
        return new Applicant(LocalDate.of(2000, 1, 1), GWANGJIN, SEOUL, "JOB_SEEKING", income, Answer.MISSING,
                Answer.MISSING, null, null, null, Set.of(), false, Set.of(), false);
    }

    private static PolicyRules rules(RegionScopeType scope, Set<Long> targets, Group root) {
        return new PolicyRules(scope, targets, null, null, root, false);
    }

    private static PolicyRules nationwide(Group root) {
        return rules(RegionScopeType.NATIONWIDE, Set.of(), root);
    }

    private static Group and(Node... children) {
        return new Group(LogicalOperator.AND, List.of(children));
    }

    private static Group or(Node... children) {
        return new Group(LogicalOperator.OR, List.of(children));
    }

    private Group alwaysTrue() {
        return and(age(ComparisonOperator.GTE, 0, null, ReferenceDateRule.EVALUATION_DATE, null));
    }

    private Condition age(ComparisonOperator op, long value, Integer upper, ReferenceDateRule rule, LocalDate date) {
        return new Condition(nextId++, EligibilityAttribute.AGE, op, value, upper == null ? null : upper.longValue(),
                Set.of(), rule, date, false);
    }

    private Condition employment(String... codes) {
        return new Condition(nextId++, EligibilityAttribute.EMPLOYMENT_STATUS, ComparisonOperator.IN, null, null,
                Set.of(codes), null, null, false);
    }

    private Condition number(EligibilityAttribute attribute, ComparisonOperator op, long value) {
        return new Condition(nextId++, attribute, op, value, null, Set.of(), null, null, false);
    }

    private Condition code(EligibilityAttribute attribute, String... codes) {
        return new Condition(nextId++, attribute, ComparisonOperator.IN, null, null, Set.of(codes), null, null, false);
    }

    private Condition other() {
        return new Condition(nextId++, EligibilityAttribute.OTHER, null, null, null, Set.of(), null, null, true);
    }
}
