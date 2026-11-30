package com.youthmate.domain.eligibility.engine;

import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public record PolicyRules(
        RegionScopeType regionScope,
        Set<Long> targetRegionIds,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        Group root,
        boolean ageConflict) {

    public sealed interface Node permits Group, Condition {
    }

    public record Group(LogicalOperator operator, List<Node> children) implements Node {
    }

    public record Condition(
            long id,
            EligibilityAttribute attribute,
            ComparisonOperator operator,
            Long value,
            Long valueUpper,
            Set<String> codes,
            ReferenceDateRule referenceDateRule,
            LocalDate referenceDate,
            boolean manualReviewRequired) implements Node {
    }
}
