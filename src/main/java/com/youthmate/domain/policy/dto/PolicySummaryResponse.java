package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import com.youthmate.domain.policy.enums.PolicyCategory;
import java.util.Arrays;
import java.util.List;

public record PolicySummaryResponse(
        Long id,
        String title,
        String agencyName,
        RegionScopeType regionScope,
        List<String> regionNames,
        List<PolicyCategory> categories,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate) {

    public static PolicySummaryResponse from(PolicySummaryRow row) {
        List<String> names = row.regionNames() == null ? List.of() : Arrays.asList(row.regionNames().split("\\|"));
        return new PolicySummaryResponse(row.id(), row.title(), row.agencyName(), row.regionScopeType(), names,
                PolicyCategory.parse(row.categories()),
                row.applicationStatus(), row.applicationStartDate(), row.applicationEndDate(), row.businessEndDate());
    }
}
