package com.youthmate.domain.policy.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import com.youthmate.domain.policy.dto.CategoryCountResponse;
import com.youthmate.domain.policy.dto.PolicyDetailResponse;
import com.youthmate.domain.policy.dto.AiSearchResponse;
import com.youthmate.domain.policy.dto.PolicyPageResponse;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.search.AiSearchService;
import com.youthmate.domain.policy.service.PolicyQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정책", description = "정책 검색·상세·AI 검색")
@RestController
@RequestMapping("/api/policies")
@RequiredArgsConstructor
public class PolicyController {

    private final PolicyQueryService policyQueryService;
    private final AiSearchService aiSearchService;

    @Operation(summary = "정책 검색", description = "키워드·지역·모집 상태·분야로 거른 목록을 페이지로 돌려준다.")
    @SecurityRequirements
    @GetMapping
    public PolicyPageResponse search(
            @RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(required = false) String regionCode,
            @RequestParam(name = "status", required = false) List<ApplicationStatus> statuses,
            @RequestParam(name = "category", required = false) List<PolicyCategory> categories,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return policyQueryService.search(keyword, regionCode, statuses, categories, page, size);
    }

    @Operation(summary = "AI 의미 검색", description = "자연어 질문을 임베딩해 의미가 가까운 정책을 찾는다. 로그인과 AI 전송 동의가 필요하다. 1위 정책의 거리가 먼 검색어는 lowRelevance가 true이고, 더 멀면 결과를 비워 돌려준다. 제목에 검색어가 들어 있는 정책은 keywordMatches로 최대 5건 함께 돌려준다(AI 결과와 겹치는 정책 제외).")
    @GetMapping("/ai-search")
    public AiSearchResponse aiSearch(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @NotBlank @Size(max = 100) String q,
            @RequestParam(required = false) String regionCode,
            @RequestParam(name = "status", required = false) List<ApplicationStatus> statuses,
            @RequestParam(name = "category", required = false) List<PolicyCategory> categories) {
        return aiSearchService.search(Long.parseLong(jwt.getSubject()), q, regionCode, statuses, categories);
    }

    @Operation(summary = "분야별 정책 수")
    @SecurityRequirements
    @GetMapping("/categories")
    public List<CategoryCountResponse> categories() {
        return policyQueryService.countByCategory();
    }

    @Operation(summary = "정책 상세")
    @SecurityRequirements
    @GetMapping("/{policyId}")
    public PolicyDetailResponse detail(@PathVariable long policyId) {
        return policyQueryService.getDetail(policyId);
    }
}
