package com.youthmate.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SpaWebConfig implements WebMvcConfigurer {

    // frontend/src/main.tsx의 라우트와 맞춘다. 빠진 경로는 새로고침하면 화면은 떠도 404 상태로 응답한다
    public static final String[] SCREEN_PATHS = {
            "/", "/policies", "/policies/*", "/terms", "/privacy", "/login", "/signup", "/signup/sent",
            "/verify-email", "/forgot-password", "/reset-password", "/onboarding", "/eligibility", "/saved",
            "/applications", "/applications/*"
    };

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String path : SCREEN_PATHS) {
            registry.addViewController(path).setViewName("forward:/index.html");
        }
    }
}
