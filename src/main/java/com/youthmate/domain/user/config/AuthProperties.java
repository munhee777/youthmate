package com.youthmate.domain.user.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 회원가입·메일 인증 설정.
 *
 * @param emailVerificationUrl 인증 메일 링크의 프런트 주소(뒤에 ?token= 이 붙는다)
 * @param emailVerificationTtl 인증 토큰 유효 시간
 * @param termsVersion         가입 시 동의하는 이용약관 문서 버전
 * @param privacyVersion       가입 시 동의하는 개인정보 수집·이용 문서 버전
 */
@ConfigurationProperties(prefix = "youthmate.auth")
public record AuthProperties(
        String emailVerificationUrl,
        Duration emailVerificationTtl,
        String termsVersion,
        String privacyVersion) {
}
