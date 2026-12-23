package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.policy.dto.PolicySummaryResponse;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.util.List;

// 정책 요약에 내 판정(myResult)을 붙인 AI 검색 항목. myResult는 프로필이 없거나 판정할 수 없으면 null,
// openToAll은 비교할 조건이 없어 ELIGIBLE인 정책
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
        LocalDate businessEndDate,
        AssessmentStatus myResult,
        boolean openToAll) {

    public static AiSearchItem of(PolicySummaryResponse p, MyPolicyResult mine) {
        return new AiSearchItem(p.id(), p.title(), p.agencyName(), p.regionScope(), p.regionNames(), p.categories(),
                p.applicationStatus(), p.applicationStartDate(), p.applicationEndDate(), p.businessEndDate(),
                mine == null ? null : mine.result(), mine != null && mine.openToAll());
    }
}
