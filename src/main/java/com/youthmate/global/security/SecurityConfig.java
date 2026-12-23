package com.youthmate.global.security;

import com.youthmate.global.config.SpaWebConfig;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ProblemDetailAuthenticationEntryPoint entryPoint) throws Exception {
        http
                // 일반 API는 쿠키를 안 쓰고, 리프레시 쿠키는 /api/auth 경로 + SameSite=Strict로 제한
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/signup",
                                "/api/auth/login",
                                "/api/auth/email-verification/**",
                                "/api/auth/password-reset/**",
                                "/api/auth/token/refresh",
                                "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/policies/*/eligibility", "/api/policies/ai-search").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/regions/**", "/api/policies/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/index.html", "/favicon.svg", "/assets/**", "/icons/**").permitAll()
                        .requestMatchers(HttpMethod.GET, SpaWebConfig.SCREEN_PATHS).permitAll()
                        .requestMatchers("/error").permitAll()
                        // 아래 화면 규칙은 디코딩 전 주소를 보므로 /%61pi 같은 주소가 통과하지 않게 먼저 막는다
                        .requestMatchers("/api/**", "/actuator/**", "/webjars/**").authenticated()
                        // 없는 화면 주소도 앱의 404 화면을 받게 한다. API와 운영 엔드포인트는 그대로 인증한다
                        .requestMatchers(SecurityConfig::isScreenRequest).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(entryPoint))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(entryPoint));
        return http.build();
    }

    // 화면 주소에는 확장자가 없다. 파일(.html, .js)은 빼서 새로 열리는 것이 없게 한다
    private static boolean isScreenRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return HttpMethod.GET.matches(request.getMethod())
                && !uri.substring(uri.lastIndexOf('/') + 1).contains(".");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
