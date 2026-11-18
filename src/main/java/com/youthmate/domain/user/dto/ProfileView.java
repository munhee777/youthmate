package com.youthmate.domain.user.dto;

import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import java.time.Instant;
import java.time.LocalDate;

public record ProfileView(
        LocalDate dateOfBirth,
        String residenceRegionCode,
        String sidoName,
        String sigunguName,
        EmploymentStatus employmentStatus,
        ProfileInputStatus personalIncomeStatus,
        Long personalAnnualGrossIncome,
        Integer personalIncomeReferenceYear,
        ProfileInputStatus householdIncomeStatus,
        Long householdAnnualGrossIncome,
        Integer householdIncomeReferenceYear,
        ProfileInputStatus householdSizeStatus,
        Integer householdSize,
        int profileRevision,
        Instant updatedAt) {
}
