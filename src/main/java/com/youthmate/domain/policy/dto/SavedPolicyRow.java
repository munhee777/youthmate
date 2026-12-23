package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.Instant;
import java.time.LocalDate;

public record SavedPolicyRow(
        Long id,
        String title,
        String agencyName,
        RegionScopeType regionScopeType,
        String regionNames,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate,
        boolean archived,
        Instant savedAt) {
}
