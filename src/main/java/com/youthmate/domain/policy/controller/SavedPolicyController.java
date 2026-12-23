package com.youthmate.domain.policy.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.youthmate.domain.policy.dto.SavedPolicyPageResponse;
import com.youthmate.domain.policy.service.SavedPolicyService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관심 정책", description = "관심 정책 저장·해제·목록")
@RestController
@RequestMapping("/api/users/me/saved-policies")
@RequiredArgsConstructor
public class SavedPolicyController {

    private final SavedPolicyService savedPolicyService;

    @Operation(summary = "관심 정책 저장")
    @PutMapping("/{policyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> save(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        savedPolicyService.save(Long.parseLong(jwt.getSubject()), policyId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "관심 정책 해제")
    @DeleteMapping("/{policyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        savedPolicyService.remove(Long.parseLong(jwt.getSubject()), policyId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "관심 정책 목록")
    @GetMapping
    public SavedPolicyPageResponse list(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return savedPolicyService.list(Long.parseLong(jwt.getSubject()), page, size);
    }
}
