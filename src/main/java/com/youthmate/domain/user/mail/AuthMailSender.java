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

/**
 * 커밋이 끝난 뒤에만 메일을 보낸다(롤백된 가입에는 메일이 가지 않는다).
 * 비동기라 가입 응답이 메일 서버를 기다리지 않고, 기존 계정 여부에 따른 응답 시간 차이도 줄어든다.
 * 발송 실패는 로그만 남기며 사용자는 인증 메일 재발송으로 다시 받을 수 있다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthMailSender {

    private final JavaMailSender mailSender;
    private final YouthmateMailProperties mailProperties;
    private final AuthProperties authProperties;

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
        }
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("인증 관련 메일 발송 실패: type={}", event.getClass().getSimpleName(), e);
        }
    }
}
