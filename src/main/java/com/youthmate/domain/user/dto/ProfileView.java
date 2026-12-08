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
        ProfileInputStatus employmentExtrasStatus,
        // 쉼표로 이어 붙인 코드(없으면 null). 응답으로 바꿀 때 집합으로 푼다
        String employmentExtras,
        ProfileInputStatus specialTargetsStatus,
        // employmentExtras와 같은 형식
        String specialTargets,
        int profileRevision,
        Instant updatedAt) {
}
