package com.youthmate.domain.eligibility.engine;

import java.time.LocalDate;

public record Applicant(
        LocalDate dateOfBirth,
        long residenceRegionId,
        long residenceSidoId,
        String employmentStatus,
        Answer personalIncome,
        Answer householdIncome,
        Answer householdSize,
        String educationLevel,
        String marriage,
        String gender) {

    // educationLevel·marriage·gender는 미입력·모름·응답 거부면 null

    // provided=false면 미입력·모름·응답 거부. referenceYear는 소득에만 쓴다
    public record Answer(boolean provided, Long value, Integer referenceYear) {

        public static final Answer MISSING = new Answer(false, null, null);
    }
}
