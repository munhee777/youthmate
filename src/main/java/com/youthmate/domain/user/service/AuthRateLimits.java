package com.youthmate.domain.user.service;

import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.global.ratelimit.RateLimiter;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthRateLimits {

    private static final int LOGIN_FAILURE_LIMIT = 5;
    private static final Duration LOGIN_FAILURE_WINDOW = Duration.ofMinutes(15);
    private static final int LOGIN_IP_LIMIT = 20;
    private static final Duration LOGIN_IP_WINDOW = Duration.ofMinutes(1);
    private static final int MAIL_EMAIL_LIMIT = 3;
    private static final int MAIL_IP_LIMIT = 10;
    private static final Duration MAIL_WINDOW = Duration.ofMinutes(10);
    private static final int LINK_IP_LIMIT = 10;
    private static final Duration LINK_IP_WINDOW = Duration.ofMinutes(1);

    private final RateLimiter rateLimiter;

    public void checkLoginAttempt(String ip) {
        rateLimiter.consume("login-ip:" + ip, LOGIN_IP_LIMIT, LOGIN_IP_WINDOW);
    }

    public void ensureLoginNotLocked(String email) {
        rateLimiter.ensureBelow(loginFailureKey(email), LOGIN_FAILURE_LIMIT);
    }

    public void recordLoginFailure(String email) {
        rateLimiter.increment(loginFailureKey(email), LOGIN_FAILURE_WINDOW);
    }

    public void resetLoginFailures(String email) {
        rateLimiter.reset(loginFailureKey(email));
    }

    // 가입·인증 재발송·재설정 요청을 합산해 이메일당 발송 횟수를 제한
    public void checkMailRequest(String email, String ip) {
        rateLimiter.consume("mail-ip:" + ip, MAIL_IP_LIMIT, MAIL_WINDOW);
        rateLimiter.consume("mail:" + emailHash(email), MAIL_EMAIL_LIMIT, MAIL_WINDOW);
    }

    public void checkLinkConfirm(String ip) {
        rateLimiter.consume("link-ip:" + ip, LINK_IP_LIMIT, LINK_IP_WINDOW);
    }

    private static String loginFailureKey(String email) {
        return "login-fail:" + emailHash(email);
    }

    private static String emailHash(String email) {
        return SecureTokens.hash(UserAuthIdentity.normalizeEmail(email));
    }
}
