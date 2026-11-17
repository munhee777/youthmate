package com.youthmate.domain.user.mail;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.global.config.YouthmateMailProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuthMailSender {

    private final JavaMailSender mailSender;
    private final YouthmateMailProperties mailProperties;
    private final AuthProperties authProperties;

    // 커밋 후 비동기 발송. 실패해도 가입은 유지되고 재발송으로 복구
    @Async
    @TransactionalEventListener
    public void send(AuthMailEvent event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailProperties.from());
        message.setTo(event.email());
        switch (event) {
            case AuthMailEvent.Verification v -> {
                message.setSubject("[YouthMate] 이메일 인증을 완료해 주세요");
                message.setText("""
                        YouthMate 가입을 환영합니다.
                        아래 링크를 눌러 이메일 인증을 완료해 주세요. 링크는 %d시간 동안 유효합니다.

                        %s?token=%s

                        본인이 가입하지 않았다면 이 메일을 무시하세요."""
                        .formatted(authProperties.emailVerificationTtl().toHours(),
                                authProperties.emailVerificationUrl(), v.rawToken()));
            }
            case AuthMailEvent.AlreadyRegistered a -> {
                message.setSubject("[YouthMate] 이미 가입된 이메일입니다");
                message.setText("""
                        이 이메일로 YouthMate 가입 요청이 들어왔지만 이미 가입된 계정이 있습니다.
                        로그인하시거나, 비밀번호가 기억나지 않으면 비밀번호 재설정을 이용해 주세요.

                        본인이 요청하지 않았다면 이 메일을 무시하세요.""");
            }
            case AuthMailEvent.PasswordReset r -> {
                message.setSubject("[YouthMate] 비밀번호 재설정 안내");
                message.setText("""
                        아래 링크에서 새 비밀번호를 설정해 주세요. 링크는 %d분 동안 유효합니다.

                        %s?token=%s

                        본인이 요청하지 않았다면 이 메일을 무시하세요. 비밀번호는 바뀌지 않습니다."""
                        .formatted(authProperties.passwordResetTtl().toMinutes(),
                                authProperties.passwordResetUrl(), r.rawToken()));
            }
            case AuthMailEvent.PasswordChanged c -> {
                message.setSubject("[YouthMate] 비밀번호가 변경되었습니다");
                message.setText("""
                        YouthMate 계정의 비밀번호가 변경되어 모든 기기에서 로그아웃되었습니다.

                        본인이 변경하지 않았다면 즉시 비밀번호 재설정을 진행해 주세요.""");
            }
        }
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("인증 관련 메일 발송 실패: type={}", event.getClass().getSimpleName(), e);
        }
    }
}
