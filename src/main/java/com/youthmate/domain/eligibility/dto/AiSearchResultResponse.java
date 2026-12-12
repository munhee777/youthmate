package com.youthmate.domain.eligibility.dto;

import java.util.List;

// eligibilityAvailable: false면 프로필이 없어 모든 myResult가 null이다. true여도 판정에 실패하면 null일 수 있다
public record AiSearchResultResponse(List<AiSearchItem> items, int page, int size, long totalCount,
                                     boolean lowRelevance, List<AiSearchItem> keywordMatches,
                                     boolean eligibilityAvailable, String queryRegion, String nameKeyword) {
}
