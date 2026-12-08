package com.youthmate.domain.user.dto;

import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentExtra;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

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
        EmploymentExtras employmentExtras,
        SpecialTargets specialTargets,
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

    public record EmploymentExtras(ProfileInputStatus status, Set<EmploymentExtra> values) {
    }

    public record SpecialTargets(ProfileInputStatus status, Set<SpecialTarget> values) {
    }

    // 쿼리가 쉼표로 이어 붙인 값을 선언 순서대로 돌려준다
    private static <T extends Enum<T>> Set<T> extras(String joined, Class<T> type) {
        Set<T> values = EnumSet.noneOf(type);
        if (joined != null && !joined.isEmpty()) {
            Arrays.stream(joined.split(",")).map(code -> Enum.valueOf(type, code)).forEach(values::add);
        }
        return values;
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
                new EmploymentExtras(v.employmentExtrasStatus(), extras(v.employmentExtras(), EmploymentExtra.class)),
                new SpecialTargets(v.specialTargetsStatus(), extras(v.specialTargets(), SpecialTarget.class)),
                v.profileRevision(),
                v.updatedAt());
    }
}
