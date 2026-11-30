package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.collect.PolicySnapshot.RuleCondition;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleGroup;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleNode;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import java.util.Objects;
import java.util.stream.Stream;

// 추가 출처와 주 출처의 차이. 표현 차이를 충돌로 세지 않도록 양쪽에 모두 값이 있을 때만 비교한다
final class SourceConflicts {

    record AgeRange(Long min, Long max) {

        static AgeRange of(ComparisonOperator operator, Long value, Long valueUpper) {
            return switch (operator) {
                case BETWEEN -> new AgeRange(value, valueUpper);
                case GTE -> new AgeRange(value, null);
                case LTE -> new AgeRange(null, value);
                case EQ -> new AgeRange(value, value);
                case IN -> new AgeRange(null, null);
            };
        }
    }

    private SourceConflicts() {
    }

    // 1살 차이는 "경계 1살은 확인 필요" 판정 규칙이 담당한다
    static boolean ageDiffers(AgeRange primary, AgeRange other) {
        return primary != null && other != null
                && (boundDiffers(primary.min(), other.min()) || boundDiffers(primary.max(), other.max()));
    }

    private static boolean boundDiffers(Long a, Long b) {
        return a != null && b != null && Math.abs(a - b) >= 2;
    }

    static boolean periodDiffers(PolicyVersion primary, PolicyVersion.Content other) {
        return primary.getApplicationPeriodType() == ApplicationPeriodType.FIXED_PERIOD
                && other.applicationPeriodType() == ApplicationPeriodType.FIXED_PERIOD
                && !(Objects.equals(primary.getApplicationStartDate(), other.applicationStartDate())
                && Objects.equals(primary.getApplicationEndDate(), other.applicationEndDate()));
    }

    static AgeRange ageOf(RuleGroup rules) {
        return conditions(rules)
                .filter(c -> c.spec().attribute() == EligibilityAttribute.AGE)
                .map(c -> AgeRange.of(c.spec().operator(), c.spec().value(), c.spec().valueUpper()))
                .findFirst().orElse(null);
    }

    private static Stream<RuleCondition> conditions(RuleNode node) {
        return node instanceof RuleCondition condition
                ? Stream.of(condition)
                : ((RuleGroup) node).children().stream().flatMap(SourceConflicts::conditions);
    }
}
