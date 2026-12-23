package com.youthmate.domain.application.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.youthmate.domain.application.dto.ApplicationDetailResponse;
import com.youthmate.domain.application.dto.ApplicationPageResponse;
import com.youthmate.domain.application.dto.ChangeStatusRequest;
import com.youthmate.domain.application.dto.ChecklistResponse;
import com.youthmate.domain.application.dto.StartApplicationRequest;
import com.youthmate.domain.application.enums.ApplicationProgress;
import com.youthmate.domain.application.service.ApplicationService;
import com.youthmate.domain.application.service.ChecklistService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "신청 관리", description = "신청 시작·진행 상태·서류 체크리스트")
@RestController
@RequestMapping("/api/users/me/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;
    private final ChecklistService checklistService;

    @Operation(summary = "신청 준비 시작", description = "정책의 신청 진행 기록을 만든다. 실제 제출은 공식 사이트에서 사용자가 직접 한다.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ApplicationDetailResponse> start(@AuthenticationPrincipal Jwt jwt,
                                                           @Valid @RequestBody StartApplicationRequest request) {
        ApplicationDetailResponse response = applicationService.start(userId(jwt), request.policyId());
        return ResponseEntity.created(URI.create("/api/users/me/applications/" + response.application().id()))
                .body(response);
    }

    @Operation(summary = "내 신청 목록")
    @GetMapping
    public ApplicationPageResponse list(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam(name = "status", required = false) List<ApplicationProgress> statuses,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return applicationService.list(userId(jwt), statuses, page, size);
    }

    @Operation(summary = "신청 상세")
    @GetMapping("/{applicationId}")
    public ApplicationDetailResponse detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId) {
        return applicationService.detail(userId(jwt), applicationId);
    }

    @Operation(summary = "신청 진행 상태 변경", description = "허용된 전이만 가능하다(예: 준비 중→제출 완료).")
    @PatchMapping("/{applicationId}/status")
    public ApplicationDetailResponse changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                                  @Valid @RequestBody ChangeStatusRequest request) {
        return applicationService.changeStatus(userId(jwt), applicationId, request);
    }

    @Operation(summary = "서류 체크리스트 조회")
    @GetMapping("/{applicationId}/checklist")
    public ChecklistResponse checklist(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId) {
        return checklistService.get(userId(jwt), applicationId);
    }

    @Operation(summary = "체크리스트 항목 완료")
    @PutMapping("/{applicationId}/checklist/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> complete(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                         @PathVariable long itemId) {
        checklistService.complete(userId(jwt), applicationId, itemId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "체크리스트 항목 완료 취소")
    @DeleteMapping("/{applicationId}/checklist/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> uncomplete(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                           @PathVariable long itemId) {
        checklistService.uncomplete(userId(jwt), applicationId, itemId);
        return ResponseEntity.noContent().build();
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
