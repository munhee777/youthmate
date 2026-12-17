package com.youthmate.domain.eligibility.controller;

import com.youthmate.domain.eligibility.dto.AiSearchItem;
import com.youthmate.domain.eligibility.dto.AiSearchResultResponse;
import com.youthmate.domain.eligibility.dto.MyPolicyResult;
import com.youthmate.domain.eligibility.service.EligibilityService;
import com.youthmate.domain.policy.dto.AiSearchResponse;
import com.youthmate.domain.policy.dto.PolicySummaryResponse;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.search.AiSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// eligibility가 policy에 의존하므로(policy → eligibility는 순환) 검색 결과에 내 판정을 붙이는 조합은 eligibility 쪽에서 한다
@Tag(name = "정책", description = "정책 검색·상세·AI 검색")
@RestController
@RequiredArgsConstructor
@Slf4j
public class AiSearchController {

    private final AiSearchService aiSearchService;
    private final EligibilityService eligibilityService;

    @Operation(summary = "AI 의미 검색", description = "자연어 질문을 임베딩해 의미가 가까운 정책을 찾는다. 로그인과 AI 전송 동의가 필요하다. 1위 정책의 거리가 먼 검색어는 lowRelevance가 true이고, 더 멀면 결과를 비워 돌려준다. 제목에 검색어가 들어 있는 정책은 keywordMatches로 최대 5건 함께 돌려준다(AI 결과와 겹치는 정책 제외). status를 주지 않으면 마감 정책은 includeClosed=true일 때만 포함한다. regionCode를 주지 않고 검색어에 지역 이름이 있으면 그 지역으로 거르고 queryRegion에 담는다(ignoreQueryRegion=true면 거르지 않는다). 줄임말(국취제, 알바)은 제목 검색에서 정식 이름으로도 찾고 그 이름을 nameKeyword에 담는다. 각 항목의 myResult는 규칙 엔진의 내 판정(순위에는 영향이 없다)이고 openToAll은 비교할 조건이 없어 받을 수 있는 정책이다. 프로필이 없으면 null이며 eligibilityAvailable이 false다.")
    @GetMapping("/api/policies/ai-search")
    public AiSearchResultResponse aiSearch(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @NotBlank @Size(max = 100) String q,
            @RequestParam(required = false) String regionCode,
            @RequestParam(name = "status", required = false) List<ApplicationStatus> statuses,
            @RequestParam(name = "category", required = false) List<PolicyCategory> categories,
            @RequestParam(defaultValue = "false") boolean includeClosed,
            @RequestParam(defaultValue = "false") boolean ignoreQueryRegion) {
        long userId = Long.parseLong(jwt.getSubject());
        AiSearchResponse found = aiSearchService.search(userId, q, regionCode, statuses, categories, includeClosed,
                ignoreQueryRegion);
        List<Long> ids = Stream.concat(found.items().stream(), found.keywordMatches().stream())
                .map(PolicySummaryResponse::id).distinct().toList();
        // 배지는 덤이다. 유료 검색 결과를 버리지 않고, 프로필이 없다는 안내가 잘못 뜨지 않게 available은 true로 둔다
        Optional<Map<Long, MyPolicyResult>> results;
        try {
            results = eligibilityService.currentMyResults(userId, ids);
        } catch (RuntimeException e) {
            log.warn("AI 검색 내 판정 실패: {}", e.getClass().getSimpleName());
            results = Optional.of(Map.of());
        }
        Map<Long, MyPolicyResult> byPolicy = results.orElse(Map.of());
        return new AiSearchResultResponse(
                found.items().stream().map(p -> AiSearchItem.of(p, byPolicy.get(p.id()))).toList(),
                found.page(), found.size(), found.totalCount(), found.lowRelevance(),
                found.keywordMatches().stream().map(p -> AiSearchItem.of(p, byPolicy.get(p.id()))).toList(),
                results.isPresent(), found.queryRegion(), found.nameKeyword());
    }
}
