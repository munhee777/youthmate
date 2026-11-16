package com.youthmate.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** 메일 발송처럼 요청 응답을 기다리게 할 필요가 없는 작업을 @Async로 실행한다(Boot 기본 실행기 사용). */
@Configuration
@EnableAsync
public class AsyncConfig {
}
