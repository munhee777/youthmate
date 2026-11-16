package com.youthmate.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 서비스가 보내는 메일의 공통 설정. SMTP 서버 자체는 spring.mail.* 로 설정한다. */
@ConfigurationProperties(prefix = "youthmate.mail")
public record YouthmateMailProperties(String from) {
}
