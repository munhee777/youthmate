package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;

// AI 검색 결과 한 행. distance는 검색어 벡터와의 코사인 거리
public record SimilarPolicyRow(
        Long id,
        String title,
        String agencyName,
        RegionScopeType regionScopeType,
        String regionNames,
        String categories,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        LocalDate businessEndDate,
        double distance) {

    public PolicySummaryRow toSummary() {
        return new PolicySummaryRow(id, title, agencyName, regionScopeType, regionNames, categories, applicationStatus,
                applicationStartDate, applicationEndDate, businessEndDate);
    }
}
