package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.policy.dto.PolicySummaryResponse;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.util.List;

// 정책 요약에 내 판정(myResult)을 붙인 AI 검색 항목. myResult는 프로필이 없거나 판정할 수 없으면 null
public record AiSearchItem(
        Long id,
        String title,
        String agencyName,
        RegionScopeType regionScope,
        List<String> regionNames,
        List<PolicyCategory> categories,
        ApplicationStatus applicationStatus,
        LocalDate applicationStartDate,
        LocalDate applicationEndDate,
        AssessmentStatus myResult) {

    public static AiSearchItem of(PolicySummaryResponse p, AssessmentStatus myResult) {
        return new AiSearchItem(p.id(), p.title(), p.agencyName(), p.regionScope(), p.regionNames(), p.categories(),
                p.applicationStatus(), p.applicationStartDate(), p.applicationEndDate(), myResult);
    }
}
