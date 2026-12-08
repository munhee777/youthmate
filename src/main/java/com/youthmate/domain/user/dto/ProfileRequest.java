package com.youthmate.domain.user.dto;

import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentExtra;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import java.util.Set;

public record ProfileRequest(
        @NotNull LocalDate dateOfBirth,
        @NotBlank @Pattern(regexp = "^[0-9]{10}$") String residenceRegionCode,
        @NotNull EmploymentStatus employmentStatus,
        @Valid Income personalIncome,
        @Valid Income householdIncome,
        @Valid Size householdSize,
        @Valid Education education,
        @Valid MarriageAnswer marriage,
        @Valid GenderAnswer gender,
        @Valid EmploymentExtras employmentExtras,
        @Valid SpecialTargets specialTargets) {

    public record Income(
            @NotNull ProfileInputStatus status,
            @PositiveOrZero Long annualGrossIncome,
            @Min(2000) @Max(2100) Integer referenceYear) {
    }

    public record Size(@NotNull ProfileInputStatus status, @Positive @Max(30) Integer size) {
    }

    public record Education(@NotNull ProfileInputStatus status, EducationLevel level) {
    }

    public record MarriageAnswer(@NotNull ProfileInputStatus status, Marriage value) {
    }

    public record GenderAnswer(@NotNull ProfileInputStatus status, Gender value) {
    }

    public record EmploymentExtras(@NotNull ProfileInputStatus status, Set<EmploymentExtra> values) {
    }

    public record SpecialTargets(@NotNull ProfileInputStatus status, Set<SpecialTarget> values) {
    }
}
