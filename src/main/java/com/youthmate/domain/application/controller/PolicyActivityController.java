package com.youthmate.domain.application.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.youthmate.domain.application.dto.PolicyActivityResponse;
import com.youthmate.domain.application.service.ApplicationService;
import com.youthmate.domain.policy.service.SavedPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관심·신청 현황", description = "정책 한 건에 대한 내 활동")
@RestController
@RequiredArgsConstructor
public class PolicyActivityController {

    private final SavedPolicyService savedPolicyService;
    private final ApplicationService applicationService;

    @Operation(summary = "정책별 내 활동", description = "관심 저장 여부와 진행 중인 신청 ID를 돌려준다.")
    @GetMapping("/api/users/me/policies/{policyId}/activity")
    public PolicyActivityResponse activity(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        long userId = Long.parseLong(jwt.getSubject());
        return new PolicyActivityResponse(savedPolicyService.isSaved(userId, policyId),
                applicationService.findInProgressId(userId, policyId).orElse(null));
    }
}
