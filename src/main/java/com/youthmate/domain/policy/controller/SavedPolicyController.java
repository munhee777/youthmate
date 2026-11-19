package com.youthmate.domain.policy.controller;

import com.youthmate.domain.policy.dto.SavedPolicyPageResponse;
import com.youthmate.domain.policy.service.SavedPolicyService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me/saved-policies")
@RequiredArgsConstructor
public class SavedPolicyController {

    private final SavedPolicyService savedPolicyService;

    @PutMapping("/{policyId}")
    public ResponseEntity<Void> save(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        savedPolicyService.save(Long.parseLong(jwt.getSubject()), policyId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{policyId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        savedPolicyService.remove(Long.parseLong(jwt.getSubject()), policyId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public SavedPolicyPageResponse list(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return savedPolicyService.list(Long.parseLong(jwt.getSubject()), page, size);
    }
}
