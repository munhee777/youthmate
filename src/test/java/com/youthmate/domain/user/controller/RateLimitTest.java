package com.youthmate.domain.user.controller;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.support.RedisTestCleaner;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class RateLimitTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired WebApplicationContext context;
    @Autowired StringRedisTemplate redis;
    @Autowired UserRepository userRepository;
    @Autowired UserAuthIdentityRepository identityRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired RefreshTokenStore refreshTokenStore;
    MockMvc mvc;

    private final String email = "rate-" + UUID.randomUUID() + "@test.com";
    private Long userId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        RedisTestCleaner.clearRateLimits(redis);
    }

    @AfterEach
    void tearDown() {
        RedisTestCleaner.clearRateLimits(redis);
        if (userId != null) {
            refreshTokenStore.deleteAllOf(userId);
        }
    }

    @Test
    void 로그인을_5번_틀리면_맞는_비밀번호도_429로_막힌다() throws Exception {
        createVerifiedUser();
        for (int i = 0; i < 5; i++) {
            login(email, "Wrong0pass!").andExpect(status().isUnauthorized());
        }

        login(email, PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
    }

    @Test
    void 로그인에_성공하면_실패_횟수가_초기화된다() throws Exception {
        createVerifiedUser();
        for (int i = 0; i < 4; i++) {
            login(email, "Wrong0pass!").andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD).andExpect(status().isOk());

        for (int i = 0; i < 4; i++) {
            login(email, "Wrong0pass!").andExpect(status().isUnauthorized());
        }
    }

    @Test
    void 없는_이메일도_똑같이_잠긴다() throws Exception {
        for (int i = 0; i < 5; i++) {
            login(email, PASSWORD).andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void 같은_IP에서_1분에_20번_넘게_로그인하면_429() throws Exception {
        for (int i = 0; i < 20; i++) {
            login("ip-" + i + "-" + email, PASSWORD).andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void 같은_이메일로_메일_요청은_10분에_3번까지() throws Exception {
        for (int i = 0; i < 3; i++) {
            mailRequest().andExpect(status().isOk());
        }
        mailRequest()
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void 링크_확인은_1분에_10번까지() throws Exception {
        for (int i = 0; i < 10; i++) {
            confirm().andExpect(status().isBadRequest());
        }
        confirm().andExpect(status().isTooManyRequests());
    }

    private void createVerifiedUser() {
        User user = userRepository.save(User.create());
        UserAuthIdentity identity = UserAuthIdentity.local(user, email, passwordEncoder.encode(PASSWORD));
        identity.markEmailVerified(Instant.now());
        identityRepository.saveAndFlush(identity);
        userId = user.getId();
    }

    private ResultActions login(String loginEmail, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(loginEmail, password)));
    }

    private ResultActions mailRequest() throws Exception {
        return mvc.perform(post("/api/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(email)));
    }

    private ResultActions confirm() throws Exception {
        return mvc.perform(post("/api/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"not-a-real-token\"}"));
    }
}
