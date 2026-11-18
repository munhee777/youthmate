package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.EmploymentStatus;
import java.time.LocalDate;

public record ProfileData(
        LocalDate dateOfBirth,
        Long residenceRegionId,
        EmploymentStatus employmentStatus,
        IncomeAnswer personalIncome,
        IncomeAnswer householdIncome,
        SizeAnswer householdSize) {

    public boolean isConsistent() {
        return personalIncome.isConsistent() && householdIncome.isConsistent() && householdSize.isConsistent();
    }
}
