package com.youthmate.domain.user.dto;

import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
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
        ProfileInputStatus educationStatus,
        EducationLevel educationLevel,
        ProfileInputStatus marriageStatus,
        Marriage marriage,
        ProfileInputStatus genderStatus,
        Gender gender,
        int profileRevision,
        Instant updatedAt) {
}
