package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public record SavedPolicyResponse(
        Long id,
        String title,
        String agencyName,
        RegionScopeType regionScope,
        List<String> regionNames,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate,
        boolean archived,
        Instant savedAt) {

    public static SavedPolicyResponse from(SavedPolicyRow row) {
        List<String> names = row.regionNames() == null ? List.of() : Arrays.asList(row.regionNames().split("\\|"));
        return new SavedPolicyResponse(row.id(), row.title(), row.agencyName(), row.regionScopeType(), names,
                row.applicationStatus(), row.applicationStartDate(), row.applicationEndDate(), row.businessEndDate(),
                row.archived(), row.savedAt());
    }
}
