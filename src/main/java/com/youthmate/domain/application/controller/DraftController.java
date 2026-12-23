package com.youthmate.domain.application.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.youthmate.domain.application.dto.DraftItemResponse;
import com.youthmate.domain.application.dto.DraftRequests;
import com.youthmate.domain.application.dto.DraftResponse;
import com.youthmate.domain.application.service.DraftService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "신청서 초안", description = "AI 신청서 초안 작성 보조")
@RestController
@RequestMapping("/api/users/me/applications/{applicationId}/drafts")
@RequiredArgsConstructor
public class DraftController {

    private final DraftService draftService;

    @Operation(summary = "초안 목록 조회")
    @GetMapping
    public DraftResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId) {
        return draftService.get(userId(jwt), applicationId);
    }

    @Operation(summary = "메모 저장")
    @PutMapping("/note")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> saveNote(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                         @Valid @RequestBody DraftRequests.Note request) {
        draftService.saveNote(userId(jwt), applicationId, request.note());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "공통 질문 초안 생성", description = "AI 전송 동의가 필요하다. 생성 결과는 사용자가 검토·수정해야 한다.")
    @PostMapping("/common")
    public DraftResponse generateCommon(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId) {
        return draftService.generateCommon(userId(jwt), applicationId);
    }

    @Operation(summary = "직접 질문 추가")
    @PostMapping("/custom")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<DraftItemResponse> addCustom(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                                       @Valid @RequestBody DraftRequests.CustomQuestion request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(draftService.addCustom(userId(jwt), applicationId, request.question(), request.charLimit()));
    }

    @Operation(summary = "질문 하나의 초안 생성", description = "AI 전송 동의가 필요하다.")
    @PostMapping("/{draftId}/generate")
    public DraftItemResponse generateOne(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                         @PathVariable long draftId) {
        return draftService.generateOne(userId(jwt), applicationId, draftId);
    }

    @Operation(summary = "초안 답변 수정")
    @PutMapping("/{draftId}")
    public DraftItemResponse updateAnswer(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                          @PathVariable long draftId, @Valid @RequestBody DraftRequests.Answer request) {
        return draftService.updateAnswer(userId(jwt), applicationId, draftId, request.answer());
    }

    @Operation(summary = "직접 추가한 질문 삭제")
    @DeleteMapping("/{draftId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteCustom(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                             @PathVariable long draftId) {
        draftService.deleteCustom(userId(jwt), applicationId, draftId);
        return ResponseEntity.noContent().build();
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
