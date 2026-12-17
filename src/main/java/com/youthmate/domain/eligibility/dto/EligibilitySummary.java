package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import java.time.LocalDate;

public record EligibilitySummary(
        long policyId, String title, ApplicationStatus applicationStatus, LocalDate applicationEndDate,
        AssessmentStatus result, boolean openToAll) {
}
