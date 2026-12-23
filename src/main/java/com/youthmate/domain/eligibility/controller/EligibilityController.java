package com.youthmate.domain.eligibility.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.youthmate.domain.eligibility.dto.ConditionAnswerRequest;
import com.youthmate.domain.eligibility.dto.EligibilityPageResponse;
import com.youthmate.domain.eligibility.dto.EligibilityResponse;
import com.youthmate.domain.eligibility.dto.MyPolicyResult;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ConditionAnswer;
import com.youthmate.domain.eligibility.service.EligibilityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "자격 판정", description = "규칙 기반 판정(충족·미충족·확인 필요)과 확인 필요 조건의 본인 답변")
@RestController
@RequiredArgsConstructor
public class EligibilityController {

    private final EligibilityService eligibilityService;

    @Operation(summary = "정책 자격 판정", description = "내 프로필과 정책 조건을 규칙으로 비교한 조건별 결과와 근거를 돌려준다. AI가 판정하지 않는다.")
    @GetMapping("/api/policies/{policyId}/eligibility")
    public EligibilityResponse assess(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId) {
        return eligibilityService.assess(Long.parseLong(jwt.getSubject()), policyId);
    }

    // 저장하지 않는 민감 조건의 답을 URL·로그에 남기지 않도록 본문으로 받는다. 본문은 {조건 ID: 답}
    @Operation(summary = "임시 답변으로 자격 판정", description = "저장하지 않는 민감 조건의 답을 본문으로 받아 이번 응답의 본인 확인 표시에만 쓴다. 본문은 {조건 ID: 답}.")
    @PostMapping("/api/policies/{policyId}/eligibility")
    public EligibilityResponse assessWithAnswers(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId,
                                                 @RequestBody Map<Long, ConditionAnswer> answers) {
        return eligibilityService.assess(Long.parseLong(jwt.getSubject()), policyId, answers);
    }

    @Operation(summary = "확인 필요 조건 답변 저장")
    @PutMapping("/api/policies/{policyId}/conditions/{conditionId}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> answer(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId,
                                       @PathVariable long conditionId, @Valid @RequestBody ConditionAnswerRequest request) {
        eligibilityService.answer(Long.parseLong(jwt.getSubject()), policyId, conditionId, request.answer());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "확인 필요 조건 답변 삭제")
    @DeleteMapping("/api/policies/{policyId}/conditions/{conditionId}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> removeAnswer(@AuthenticationPrincipal Jwt jwt, @PathVariable long policyId,
                                             @PathVariable long conditionId) {
        eligibilityService.removeAnswer(Long.parseLong(jwt.getSubject()), policyId, conditionId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "내 정책 판정 목록", description = "결과(충족·미충족·확인 필요)로 거른 판정 목록을 페이지로 돌려준다. 마감된 정책은 includeClosed=true일 때만 목록과 counts에 포함한다.")
    @GetMapping("/api/users/me/eligibility")
    public EligibilityPageResponse list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "result", required = false) List<AssessmentStatus> results,
            @RequestParam(defaultValue = "false") boolean includeClosed,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return eligibilityService.list(Long.parseLong(jwt.getSubject()), results, includeClosed, page, size);
    }

    @Operation(summary = "여러 정책의 내 판정", description = "정책 목록 카드에 붙일 판정 결과를 한 번에 돌려준다(최대 50건). 프로필이 없으면 빈 목록이고, 현재 버전이 없는 정책은 빠진다.")
    @GetMapping("/api/users/me/eligibility/statuses")
    public List<MyPolicyResult> statuses(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @Size(max = 50) List<Long> policyIds) {
        return eligibilityService.myResults(Long.parseLong(jwt.getSubject()), policyIds);
    }
}
