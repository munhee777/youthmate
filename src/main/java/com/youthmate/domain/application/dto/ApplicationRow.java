package com.youthmate.domain.application.dto;

import com.youthmate.domain.application.enums.ApplicationProgress;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import java.time.Instant;
import java.time.LocalDate;

public record ApplicationRow(
        Long id,
        Long policyId,
        Long policyVersionId,
        String title,
        String agencyName,
        String applicationUrl,
        String siteUrl,
        String noticeUrl,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        boolean archived,
        ApplicationProgress status,
        Instant submittedAt,
        Instant createdAt,
        Instant updatedAt) {
}
