package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;

public record PolicyDetailRow(
        Long id,
        Long versionId,
        int versionNo,
        String title,
        String description,
        String supportContent,
        String agencyName,
        RegionScopeType regionScopeType,
        ApplicationPeriodType applicationPeriodType,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate,
        String applicationMethod,
        String applicationUrl,
        String siteUrl,
        String noticeUrl) {
}
