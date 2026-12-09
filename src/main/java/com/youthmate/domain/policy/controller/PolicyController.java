package com.youthmate.domain.policy.controller;

import com.youthmate.domain.policy.dto.CategoryCountResponse;
import com.youthmate.domain.policy.dto.PolicyDetailResponse;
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

@RestController
@RequestMapping("/api/policies")
@RequiredArgsConstructor
public class PolicyController {

    private final PolicyQueryService policyQueryService;
    private final AiSearchService aiSearchService;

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

    @GetMapping("/ai-search")
    public PolicyPageResponse aiSearch(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @NotBlank @Size(max = 100) String q,
            @RequestParam(required = false) String regionCode,
            @RequestParam(name = "status", required = false) List<ApplicationStatus> statuses,
            @RequestParam(name = "category", required = false) List<PolicyCategory> categories) {
        return aiSearchService.search(Long.parseLong(jwt.getSubject()), q, regionCode, statuses, categories);
    }

    @GetMapping("/categories")
    public List<CategoryCountResponse> categories() {
        return policyQueryService.countByCategory();
    }

    @GetMapping("/{policyId}")
    public PolicyDetailResponse detail(@PathVariable long policyId) {
        return policyQueryService.getDetail(policyId);
    }
}
