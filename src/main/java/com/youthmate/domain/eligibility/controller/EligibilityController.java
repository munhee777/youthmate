package com.youthmate.domain.eligibility.controller;

import com.youthmate.domain.eligibility.dto.ConditionAnswerRequest;
import com.youthmate.domain.eligibility.dto.EligibilityPageResponse;
import com.youthmate.domain.eligibility.dto.EligibilityResponse;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ConditionAnswer;
import com.youthmate.domain.eligibility.service.EligibilityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    // 저장하지 않는 민감 조건의 답을 URL·로그에 남기지 않도록 본문으로 받는다. 본문은 {조건 ID: 답}
    @PostMapping("/api/policies/{policyId}/eligibility")
    public EligibilityResponse assessWithAnswers(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId,
                                                 @RequestBody Map<Long, ConditionAnswer> answers) {
        return eligibilityService.assess(Long.parseLong(jwt.getSubject()), policyId, answers);
    }

    @PutMapping("/api/policies/{policyId}/conditions/{conditionId}/answer")
    public ResponseEntity<Void> answer(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId,
                                       @PathVariable long conditionId, @Valid @RequestBody ConditionAnswerRequest request) {
        eligibilityService.answer(Long.parseLong(jwt.getSubject()), policyId, conditionId, request.answer());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/policies/{policyId}/conditions/{conditionId}/answer")
    public ResponseEntity<Void> removeAnswer(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId,
                                             @PathVariable long conditionId) {
        eligibilityService.removeAnswer(Long.parseLong(jwt.getSubject()), policyId, conditionId);
        return ResponseEntity.noContent().build();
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
