package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;

public final class EligibilityRows {

    private EligibilityRows() {
    }

    public record ApplicantRow(
            LocalDate dateOfBirth,
            long residenceRegionId,
            long residenceSidoId,
            String employmentStatus,
            String personalIncomeStatus,
            Long personalAnnualGrossIncome,
            Integer personalIncomeReferenceYear,
            String householdIncomeStatus,
            Long householdAnnualGrossIncome,
            Integer householdIncomeReferenceYear,
            String householdSizeStatus,
            Integer householdSize,
            String educationLevel,
            String marriage,
            String gender,
            String employmentExtrasStatus,
            // 쉼표로 이어 붙인 코드(없으면 null)
            String employmentExtras,
            String specialTargetsStatus,
            // employmentExtras와 같은 형식
            String specialTargets,
            int profileRevision) {
    }

    public record VersionRow(
            long policyId,
            long versionId,
            String title,
            RegionScopeType regionScopeType,
            ApplicationStatus applicationStatus,
            LocalDate applicationStartDate,
            LocalDate applicationEndDate,
            boolean ageConflict) {
    }

    public record TargetRow(long versionId, long regionId) {
    }

    public record GroupRow(long id, long versionId, Long parentGroupId, LogicalOperator logicalOperator, int sortOrder) {
    }

    public record ConditionRow(
            long id,
            long groupId,
            EligibilityAttribute attributeCode,
            ComparisonOperator comparisonOperator,
            Long valueNumber,
            Long valueNumberUpper,
            ReferenceDateRule referenceDateRule,
            LocalDate referenceDate,
            boolean manualReviewRequired,
            int sortOrder) {
    }

    public record ValueRow(long conditionId, String valueCode) {
    }

    public record OtherConditionRow(long id, String sourceExcerpt) {
    }
}
