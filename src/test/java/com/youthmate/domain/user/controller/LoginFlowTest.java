package com.youthmate.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import com.youthmate.support.RedisTestCleaner;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class LoginFlowTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired WebApplicationContext context;
    @Autowired StringRedisTemplate redis;
    @Autowired UserRepository userRepository;
    @Autowired UserAuthIdentityRepository identityRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired RefreshTokenStore refreshTokenStore;
    MockMvc mvc;

    private final String email = "login-" + UUID.randomUUID() + "@test.com";
    private Long userId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        RedisTestCleaner.clearRateLimits(redis);
    }

    @AfterEach
    void cleanUpRedis() {
        if (userId != null) {
            refreshTokenStore.deleteAllOf(userId);
        }
    }

    @Test
    void 인증된_계정으로_로그인하면_액세스_토큰과_리프레시_쿠키를_받고_보호_API를_쓸_수_있다() throws Exception {
        createUser(true);

        MvcResult login = login(email, PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(1800))
                .andReturn();

        String setCookie = login.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("refresh_token=", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth");

        mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void 토큰_없이_보호_API를_부르면_401_ProblemDetail() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void 없는_계정과_틀린_비밀번호는_같은_에러() throws Exception {
        createUser(true);

        login("nobody-" + UUID.randomUUID() + "@test.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login(email, "Wrong0pass!")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void 비밀번호가_맞아도_미인증이면_403() throws Exception {
        createUser(false);

        login(email, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
    }

    @Test
    void 리프레시하면_새_토큰을_받고_이전_리프레시_토큰을_재사용하면_모두_폐기된다() throws Exception {
        createUser(true);
        Cookie first = refreshCookie(login(email, PASSWORD).andReturn());

        MvcResult refreshed = mvc.perform(post("/api/auth/token/refresh").cookie(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        Cookie second = refreshCookie(refreshed);
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        expireReuseGrace();
        mvc.perform(post("/api/auth/token/refresh").cookie(first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
        mvc.perform(post("/api/auth/token/refresh").cookie(second))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 갱신_응답을_못_받아_유예_시간_안에_이전_토큰이_다시_오면_세션을_유지한다() throws Exception {
        createUser(true);
        Cookie first = refreshCookie(login(email, PASSWORD).andReturn());
        // 서버는 갱신했지만 브라우저가 응답을 받지 못한 상황
        Cookie lost = refreshCookie(mvc.perform(post("/api/auth/token/refresh").cookie(first))
                .andExpect(status().isOk()).andReturn());

        MvcResult retried = mvc.perform(post("/api/auth/token/refresh").cookie(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        mvc.perform(post("/api/auth/token/refresh").cookie(refreshCookie(retried)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/token/refresh").cookie(lost))
                .andExpect(status().isOk());
    }

    @Test
    void 로그아웃하면_쿠키가_지워지고_그_리프레시_토큰은_쓸_수_없다() throws Exception {
        createUser(true);
        Cookie refresh = refreshCookie(login(email, PASSWORD).andReturn());

        MvcResult logout = mvc.perform(post("/api/auth/logout").cookie(refresh))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logout.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        mvc.perform(post("/api/auth/token/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 쿠키_없이_리프레시하면_401() throws Exception {
        mvc.perform(post("/api/auth/token/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    private void createUser(boolean verified) {
        User user = userRepository.save(User.create());
        UserAuthIdentity identity = UserAuthIdentity.local(user, email, passwordEncoder.encode(PASSWORD));
        if (verified) {
            identity.markEmailVerified(Instant.now());
        }
        identityRepository.saveAndFlush(identity);
        userId = user.getId();
    }

    private org.springframework.test.web.servlet.ResultActions login(String loginEmail, String password)
            throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(loginEmail, password)));
    }

    private static String accessToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    // 유예 시간이 지난 상황을 만든다
    private void expireReuseGrace() {
        redis.delete(redis.keys("refresh-grace:*"));
    }

    private static Cookie refreshCookie(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie("refresh_token");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    @Test
    void 이메일의_널_문자는_500이_아니라_400이다() throws Exception {
        login("a\\u0000b@test.com", PASSWORD).andExpect(status().isBadRequest());
    }

    @Test
    void 로그아웃하면_직전에_바뀐_유예_토큰도_무효이고_다른_기기_로그인은_유지된다() throws Exception {
        createUser(true);
        Cookie first = refreshCookie(login(email, PASSWORD).andReturn());
        Cookie otherDevice = refreshCookie(login(email, PASSWORD).andReturn());
        Cookie second = refreshCookie(mvc.perform(post("/api/auth/token/refresh").cookie(first)).andReturn());
        Cookie third = refreshCookie(mvc.perform(post("/api/auth/token/refresh").cookie(second)).andReturn());

        mvc.perform(post("/api/auth/logout").cookie(third)).andExpect(status().isNoContent());

        for (Cookie ended : new Cookie[] {first, second, third}) {
            mvc.perform(post("/api/auth/token/refresh").cookie(ended)).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/token/refresh").cookie(otherDevice)).andExpect(status().isOk());
    }
}
