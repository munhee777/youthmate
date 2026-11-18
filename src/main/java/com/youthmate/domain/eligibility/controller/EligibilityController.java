package com.youthmate.domain.eligibility.controller;

import com.youthmate.domain.eligibility.dto.EligibilityPageResponse;
import com.youthmate.domain.eligibility.dto.EligibilityResponse;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.service.EligibilityService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class EligibilityController {

    private final EligibilityService eligibilityService;

    @GetMapping("/api/policies/{policyId}/eligibility")
    public EligibilityResponse assess(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        return eligibilityService.assess(Long.parseLong(jwt.getSubject()), policyId);
    }

    @GetMapping("/api/users/me/eligibility")
    public EligibilityPageResponse list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "result", required = false) List<AssessmentStatus> results,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return eligibilityService.list(Long.parseLong(jwt.getSubject()), results, page, size);
    }
}
