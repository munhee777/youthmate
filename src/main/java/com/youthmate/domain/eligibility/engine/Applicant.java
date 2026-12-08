package com.youthmate.domain.eligibility.engine;

import java.time.LocalDate;
import java.util.Set;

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
        String gender,
        Set<String> employmentExtras,
        boolean employmentExtrasAnswered,
        Set<String> specialTargets,
        boolean specialTargetsAnswered) {

    // educationLevel·marriage·gender는 미입력·모름·응답 거부면 null.
    // employmentExtras는 대표 취업 상태와 겹칠 수 있는 추가 항목, employmentExtrasAnswered는 그 질문에 답했는지(고른 게 없으면 "해당 없음").
    // specialTargets·specialTargetsAnswered도 같은 방식(중소기업 재직·군 복무 중)

    // provided=false면 미입력·모름·응답 거부. referenceYear는 소득에만 쓴다
    public record Answer(boolean provided, Long value, Integer referenceYear) {

        public static final Answer MISSING = new Answer(false, null, null);
    }
}
