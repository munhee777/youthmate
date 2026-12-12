package com.youthmate.domain.policy.dto;

import java.util.List;

// keywordMatches: 제목에 검색어가 들어 있는 정책(AI 결과와 겹치는 정책은 뺀 최대 5건)
// queryRegion: 검색어에서 읽어 필터로 적용한 지역 이름. nameKeyword: 줄임말을 풀어 이름 검색에 함께 쓴 말. 둘 다 없으면 null
public record AiSearchResponse(List<PolicySummaryResponse> items, int page, int size, long totalCount,
                               boolean lowRelevance, List<PolicySummaryResponse> keywordMatches,
                               String queryRegion, String nameKeyword) {
}
