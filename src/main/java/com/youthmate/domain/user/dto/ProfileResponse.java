package com.youthmate.domain.user.dto;

import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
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
        Education education,
        MarriageAnswer marriage,
        GenderAnswer gender,
        int profileRevision,
        Instant updatedAt) {

    public record Region(String code, String sidoName, String sigunguName) {
    }

    public record Income(ProfileInputStatus status, Long annualGrossIncome, Integer referenceYear) {
    }

    public record Size(ProfileInputStatus status, Integer size) {
    }

    public record Education(ProfileInputStatus status, EducationLevel level) {
    }

    public record MarriageAnswer(ProfileInputStatus status, Marriage value) {
    }

    public record GenderAnswer(ProfileInputStatus status, Gender value) {
    }

    public static ProfileResponse from(ProfileView v) {
        return new ProfileResponse(
                v.dateOfBirth(),
                new Region(v.residenceRegionCode(), v.sidoName(), v.sigunguName()),
                v.employmentStatus(),
                new Income(v.personalIncomeStatus(), v.personalAnnualGrossIncome(), v.personalIncomeReferenceYear()),
                new Income(v.householdIncomeStatus(), v.householdAnnualGrossIncome(), v.householdIncomeReferenceYear()),
                new Size(v.householdSizeStatus(), v.householdSize()),
                new Education(v.educationStatus(), v.educationLevel()),
                new MarriageAnswer(v.marriageStatus(), v.marriage()),
                new GenderAnswer(v.genderStatus(), v.gender()),
                v.profileRevision(),
                v.updatedAt());
    }
}
