package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.dto.PolicyQueryRows.RegionRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.SourceRow;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.util.List;

public record PolicyDetailResponse(
        Long id,
        int versionNo,
        String title,
        String description,
        String supportContent,
        String agencyName,
        List<PolicyCategory> categories,
        RegionScopeType regionScope,
        List<RegionRow> regions,
        ApplicationPeriodType applicationPeriodType,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate,
        String applicationMethod,
        String applicationUrl,
        String siteUrl,
        String noticeUrl,
        List<SourceRow> sources,
        RuleGroup eligibility) {

    public sealed interface RuleNode permits RuleGroup, RuleCondition {
        String type();
    }

    public record RuleGroup(String type, LogicalOperator operator, List<RuleNode> items) implements RuleNode {

        public RuleGroup(LogicalOperator operator, List<RuleNode> items) {
            this("GROUP", operator, items);
        }
    }

    public record RuleCondition(
            String type,
            Long id,
            EligibilityAttribute attribute,
            ComparisonOperator operator,
            Long value,
            Long valueUpper,
            List<String> values,
            ReferenceDateRule referenceDateRule,
            LocalDate referenceDate,
            String sourceExcerpt,
            boolean manualReviewRequired) implements RuleNode {
    }
}
