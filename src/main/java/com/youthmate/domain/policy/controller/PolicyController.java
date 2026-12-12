package com.youthmate.domain.policy.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import com.youthmate.domain.policy.dto.CategoryCountResponse;
import com.youthmate.domain.policy.dto.PolicyDetailResponse;
import com.youthmate.domain.policy.dto.PolicyPageResponse;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.service.PolicyQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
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
