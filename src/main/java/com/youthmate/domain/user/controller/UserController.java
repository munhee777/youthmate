package com.youthmate.domain.user.controller;

import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.youthmate.domain.user.dto.MeResponse;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.dto.ProfileResponse;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.service.AiConsentService;
import com.youthmate.domain.user.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "사용자", description = "내 정보·프로필·AI 전송 동의")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserAuthIdentityRepository identityRepository;
    private final UserRepository userRepository;
    private final ProfileService profileService;
    private final AiConsentService aiConsentService;

    @Operation(summary = "내 계정 정보")
    @GetMapping("/me")
    @Transactional(readOnly = true)
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        // 탈퇴한 뒤에도 액세스 토큰은 만료 전까지 유효하다
        if (!userRepository.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String email = identityRepository.findByUserIdAndProvider(userId, AuthProvider.LOCAL)
                .map(UserAuthIdentity::getLoginEmailNormalized)
                .orElse(null);
        return new MeResponse(userId, email, profileService.exists(userId));
    }

    @Operation(summary = "내 프로필 조회")
    @GetMapping("/me/profile")
    public ProfileResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return profileService.find(Long.parseLong(jwt.getSubject()));
    }

    @Operation(summary = "내 프로필 저장", description = "자격 판정에 쓰이는 조건(나이·지역·소득 등)을 저장한다.")
    @PutMapping("/me/profile")
    public ProfileResponse saveProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileRequest request) {
        return profileService.save(Long.parseLong(jwt.getSubject()), request);
    }

    @Operation(summary = "AI 전송 동의", description = "AI 검색·신청서 초안은 동의한 사용자만 쓸 수 있다.")
    @PutMapping("/me/consents/ai-transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> agreeAiTransfer(@AuthenticationPrincipal Jwt jwt) {
        aiConsentService.agree(Long.parseLong(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "AI 전송 동의 철회")
    @DeleteMapping("/me/consents/ai-transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> withdrawAiTransfer(@AuthenticationPrincipal Jwt jwt) {
        aiConsentService.withdraw(Long.parseLong(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }
}
