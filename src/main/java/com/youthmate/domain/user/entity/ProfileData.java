package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentExtra;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
import com.youthmate.domain.user.enums.SpecialTarget;
import java.time.LocalDate;

public record ProfileData(
        LocalDate dateOfBirth,
        Long residenceRegionId,
        EmploymentStatus employmentStatus,
        IncomeAnswer personalIncome,
        IncomeAnswer householdIncome,
        SizeAnswer householdSize,
        ChoiceAnswer<EducationLevel> education,
        ChoiceAnswer<Marriage> marriage,
        ChoiceAnswer<Gender> gender,
        ExtrasAnswer<EmploymentExtra> employmentExtras,
        ExtrasAnswer<SpecialTarget> specialTargets) {

    public boolean isConsistent() {
        return personalIncome.isConsistent() && householdIncome.isConsistent() && householdSize.isConsistent()
                && education.isConsistent() && marriage.isConsistent() && gender.isConsistent()
                && employmentExtras.isConsistent() && specialTargets.isConsistent();
    }
}
