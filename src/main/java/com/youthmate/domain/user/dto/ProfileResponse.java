package com.youthmate.domain.user.dto;

import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import java.time.Instant;
import java.time.LocalDate;

public record ProfileResponse(
        LocalDate dateOfBirth,
        Region residenceRegion,
        EmploymentStatus employmentStatus,
        Income personalIncome,
        Income householdIncome,
        Size householdSize,
        int profileRevision,
        Instant updatedAt) {

    public record Region(String code, String sidoName, String sigunguName) {
    }

    public record Income(ProfileInputStatus status, Long annualGrossIncome, Integer referenceYear) {
    }

    public record Size(ProfileInputStatus status, Integer size) {
    }

    public static ProfileResponse from(ProfileView v) {
        return new ProfileResponse(
                v.dateOfBirth(),
                new Region(v.residenceRegionCode(), v.sidoName(), v.sigunguName()),
                v.employmentStatus(),
                new Income(v.personalIncomeStatus(), v.personalAnnualGrossIncome(), v.personalIncomeReferenceYear()),
                new Income(v.householdIncomeStatus(), v.householdAnnualGrossIncome(), v.householdIncomeReferenceYear()),
                new Size(v.householdSizeStatus(), v.householdSize()),
                v.profileRevision(),
                v.updatedAt());
    }
}
