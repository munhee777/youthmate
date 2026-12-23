package com.youthmate.domain.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import com.youthmate.domain.user.dto.EmailVerificationConfirmRequest;
import com.youthmate.domain.user.dto.EmailVerificationResendRequest;
import com.youthmate.domain.user.dto.LoginRequest;
import com.youthmate.domain.user.dto.MessageResponse;
import com.youthmate.domain.user.dto.PasswordResetConfirmRequest;
import com.youthmate.domain.user.dto.PasswordResetRequest;
import com.youthmate.domain.user.dto.SignupRequest;
import com.youthmate.domain.user.dto.TokenResponse;
import com.youthmate.domain.user.dto.WithdrawRequest;
import com.youthmate.domain.user.service.AccountService;
import com.youthmate.domain.user.service.AuthRateLimits;
import com.youthmate.domain.user.service.EmailVerificationService;
import com.youthmate.domain.user.service.LoginService;
import com.youthmate.domain.user.service.PasswordResetService;
import com.youthmate.domain.user.service.SignupService;
import com.youthmate.domain.user.service.TokenService;
import com.youthmate.domain.user.service.TokenService.TokenPair;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.global.security.JwtProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "인증", description = "회원가입·메일 인증·로그인·토큰 갱신·비밀번호 재설정·탈퇴")
@SecurityRequirements
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final MessageResponse MAIL_SENT =
            new MessageResponse("인증 메일을 보냈습니다. 메일함을 확인하세요.");

    static final String REFRESH_COOKIE = "refresh_token";
    private static final String REFRESH_COOKIE_PATH = "/api/auth";

    private final SignupService signupService;
    private final EmailVerificationService emailVerificationService;
    private final LoginService loginService;
    private final PasswordResetService passwordResetService;
    private final TokenService tokenService;
    private final JwtProperties jwtProperties;
    private final AuthRateLimits rateLimits;
    private final AccountService accountService;

    @Operation(summary = "회원가입", description = "가입 후 인증 메일을 보낸다. 메일 인증 전에는 로그인할 수 없다.")
    @PostMapping("/signup")
    public MessageResponse signup(@Valid @RequestBody SignupRequest request, HttpServletRequest http) {
        rateLimits.checkMailRequest(request.email(), http.getRemoteAddr());
        signupService.signup(request.email(), request.password());
        return MAIL_SENT;
    }

    @Operation(summary = "인증 메일 재발송")
    @PostMapping("/email-verification/resend")
    public MessageResponse resend(@Valid @RequestBody EmailVerificationResendRequest request,
                                  HttpServletRequest http) {
        rateLimits.checkMailRequest(request.email(), http.getRemoteAddr());
        emailVerificationService.resend(request.email());
        return MAIL_SENT;
    }

    @Operation(summary = "이메일 인증 확인", description = "메일 링크의 토큰으로 인증을 완료한다.")
    @PostMapping("/email-verification/confirm")
    public MessageResponse confirm(@Valid @RequestBody EmailVerificationConfirmRequest request,
                                   HttpServletRequest http) {
        rateLimits.checkLinkConfirm(http.getRemoteAddr());
        emailVerificationService.confirm(request.token());
        return new MessageResponse("이메일 인증이 완료되었습니다.");
    }

    @Operation(summary = "비밀번호 재설정 메일 요청")
    @PostMapping("/password-reset/request")
    public MessageResponse requestPasswordReset(@Valid @RequestBody PasswordResetRequest request,
                                                HttpServletRequest http) {
        rateLimits.checkMailRequest(request.email(), http.getRemoteAddr());
        passwordResetService.request(request.email());
        return new MessageResponse("비밀번호 재설정 안내 메일을 보냈습니다. 메일함을 확인하세요.");
    }

    @Operation(summary = "비밀번호 재설정 확정", description = "메일 링크의 토큰과 새 비밀번호로 변경한다.")
    @PostMapping("/password-reset/confirm")
    public MessageResponse confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request,
                                                HttpServletRequest http) {
        rateLimits.checkLinkConfirm(http.getRemoteAddr());
        passwordResetService.confirm(request.token(), request.newPassword());
        return new MessageResponse("비밀번호가 변경되었습니다. 새 비밀번호로 로그인하세요.");
    }

    @Operation(summary = "로그인", description = "액세스 토큰은 본문으로, 리프레시 토큰은 HttpOnly 쿠키로 내려준다.")
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        rateLimits.checkLoginAttempt(http.getRemoteAddr());
        return withTokens(loginService.login(request.email(), request.password()));
    }

    @Operation(summary = "액세스 토큰 갱신", description = "리프레시 쿠키를 회전(rotate)해 새 토큰을 발급한다.")
    @PostMapping("/token/refresh")
    public ResponseEntity<TokenResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        return withTokens(tokenService.rotate(refreshToken));
    }

    @Operation(summary = "로그아웃", description = "리프레시 토큰을 폐기하고 쿠키를 지운다.")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            tokenService.revoke(refreshToken);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    // 로그인이 필요한 경로다(공개 목록에 없음). 쿠키 경로가 /api/auth라 여기서 리프레시 쿠키도 지운다
    @Operation(summary = "회원 탈퇴", description = "비밀번호를 확인한 뒤 탈퇴 처리한다.")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> withdraw(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WithdrawRequest request) {
        accountService.withdraw(Long.parseLong(jwt.getSubject()), request.password());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseEntity<TokenResponse> withTokens(TokenPair tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookie(tokens.refreshToken(), jwtProperties.refreshTokenTtl()).toString())
                .body(TokenResponse.bearer(tokens.accessToken(), tokens.expiresIn()));
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
