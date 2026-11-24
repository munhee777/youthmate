package com.youthmate.domain.application.controller;

import com.youthmate.domain.application.dto.PolicyActivityResponse;
import com.youthmate.domain.application.service.ApplicationService;
import com.youthmate.domain.policy.service.SavedPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PolicyActivityController {

    private final SavedPolicyService savedPolicyService;
    private final ApplicationService applicationService;

    @GetMapping("/api/users/me/policies/{policyId}/activity")
    public PolicyActivityResponse activity(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        long userId = Long.parseLong(jwt.getSubject());
        return new PolicyActivityResponse(savedPolicyService.isSaved(userId, policyId),
                applicationService.findInProgressId(userId, policyId).orElse(null));
    }
}
