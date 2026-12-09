package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.SourceCode;
import java.time.Instant;
import java.time.LocalDate;

public final class PolicyQueryRows {

    private PolicyQueryRows() {
    }

    public record RegionRow(String code, String name) {
    }

    public record SourceRow(SourceCode sourceCode, String sourceUrl, Instant lastCheckedAt, boolean primarySource,
                            boolean ageConflict, boolean periodConflict) {
    }

    public record GroupRow(Long id, Long parentGroupId, LogicalOperator logicalOperator, int sortOrder) {
    }

    public record ConditionRow(
            Long id,
            Long groupId,
            EligibilityAttribute attributeCode,
            ComparisonOperator comparisonOperator,
            Long valueNumber,
            Long valueNumberUpper,
            ReferenceDateRule referenceDateRule,
            LocalDate referenceDate,
            String sourceExcerpt,
            boolean manualReviewRequired,
            int sortOrder) {
    }

    public record ConditionValueRow(Long conditionId, String valueCode) {
    }

    // textHash는 저장된 임베딩의 해시(없으면 null)
    public record EmbeddingSourceRow(long policyId, String title, String agencyName, String description,
                                     String supportContent, String textHash) {
    }

    public record EmbeddingExcerptRow(long policyId, String sourceExcerpt) {
    }
}
