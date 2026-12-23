package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;

public record PolicySummaryRow(
        Long id,
        String title,
        String agencyName,
        RegionScopeType regionScopeType,
        String regionNames,
        String categories,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate) {
}
