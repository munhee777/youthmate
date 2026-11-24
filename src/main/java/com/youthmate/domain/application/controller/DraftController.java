package com.youthmate.domain.application.controller;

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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me/applications/{applicationId}/drafts")
@RequiredArgsConstructor
public class DraftController {

    private final DraftService draftService;

    @GetMapping
    public DraftResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId) {
        return draftService.get(userId(jwt), applicationId);
    }

    @PutMapping("/note")
    public ResponseEntity<Void> saveNote(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                         @Valid @RequestBody DraftRequests.Note request) {
        draftService.saveNote(userId(jwt), applicationId, request.note());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/common")
    public DraftResponse generateCommon(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId) {
        return draftService.generateCommon(userId(jwt), applicationId);
    }

    @PostMapping("/custom")
    public ResponseEntity<DraftItemResponse> addCustom(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                                       @Valid @RequestBody DraftRequests.CustomQuestion request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(draftService.addCustom(userId(jwt), applicationId, request.question(), request.charLimit()));
    }

    @PostMapping("/{draftId}/generate")
    public DraftItemResponse generateOne(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                         @PathVariable long draftId) {
        return draftService.generateOne(userId(jwt), applicationId, draftId);
    }

    @PutMapping("/{draftId}")
    public DraftItemResponse updateAnswer(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                          @PathVariable long draftId, @Valid @RequestBody DraftRequests.Answer request) {
        return draftService.updateAnswer(userId(jwt), applicationId, draftId, request.answer());
    }

    @DeleteMapping("/{draftId}")
    public ResponseEntity<Void> deleteCustom(@AuthenticationPrincipal Jwt jwt, @PathVariable long applicationId,
                                             @PathVariable long draftId) {
        draftService.deleteCustom(userId(jwt), applicationId, draftId);
        return ResponseEntity.noContent().build();
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
