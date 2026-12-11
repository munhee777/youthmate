package com.youthmate.domain.policy.dto;

import java.util.List;

// keywordMatches: 제목에 검색어가 들어 있는 정책(AI 결과와 겹치는 정책은 뺀 최대 5건)
public record AiSearchResponse(List<PolicySummaryResponse> items, int page, int size, long totalCount,
                               boolean lowRelevance, List<PolicySummaryResponse> keywordMatches) {
}
