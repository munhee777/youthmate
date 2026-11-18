package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.ProfileInputStatus;

public record IncomeAnswer(ProfileInputStatus status, Long annualGrossIncome, Integer referenceYear) {

    public static final IncomeAnswer NOT_ANSWERED = new IncomeAnswer(ProfileInputStatus.NOT_ANSWERED, null, null);

    public boolean isConsistent() {
        boolean hasValue = annualGrossIncome != null && referenceYear != null;
        boolean noValue = annualGrossIncome == null && referenceYear == null;
        return status == ProfileInputStatus.PROVIDED ? hasValue : noValue;
    }
}
