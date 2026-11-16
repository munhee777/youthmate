package com.youthmate.domain.user.controller;

import com.youthmate.domain.user.dto.EmailVerificationConfirmRequest;
import com.youthmate.domain.user.dto.EmailVerificationResendRequest;
import com.youthmate.domain.user.dto.MessageResponse;
import com.youthmate.domain.user.dto.SignupRequest;
import com.youthmate.domain.user.service.EmailVerificationService;
import com.youthmate.domain.user.service.SignupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    /** 가입·재발송은 계정 존재 여부와 무관하게 같은 문구를 돌려준다. */
    private static final MessageResponse MAIL_SENT =
            new MessageResponse("인증 메일을 보냈습니다. 메일함을 확인하세요.");

    private final SignupService signupService;
    private final EmailVerificationService emailVerificationService;

    @PostMapping("/signup")
    public MessageResponse signup(@Valid @RequestBody SignupRequest request) {
        signupService.signup(request.email(), request.password());
        return MAIL_SENT;
    }

    @PostMapping("/email-verification/resend")
    public MessageResponse resend(@Valid @RequestBody EmailVerificationResendRequest request) {
        emailVerificationService.resend(request.email());
        return MAIL_SENT;
    }

    @PostMapping("/email-verification/confirm")
    public MessageResponse confirm(@Valid @RequestBody EmailVerificationConfirmRequest request) {
        emailVerificationService.confirm(request.token());
        return new MessageResponse("이메일 인증이 완료되었습니다.");
    }
}
