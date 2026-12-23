package com.youthmate.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.youthmate.domain.application.service.ApplicationService;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.entity.UserConsent;
import com.youthmate.domain.user.enums.ConsentType;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.repository.UserConsentRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.ProfileService;
import com.youthmate.domain.user.service.TokenService;
import com.youthmate.domain.user.service.TokenService.TokenPair;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.support.RedisTestCleaner;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class WithdrawFlowTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired WebApplicationContext context;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository userRepository;
    @Autowired UserAuthIdentityRepository identityRepository;
    @Autowired UserConsentRepository consentRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    @Autowired ProfileService profileService;
    @Autowired ApplicationService applicationService;
    MockMvc mvc;

    private Long userId;
    private TokenPair tokens;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        RedisTestCleaner.clearRateLimits(redis);
        User user = userRepository.save(User.create());
        userId = user.getId();
        UserAuthIdentity identity = UserAuthIdentity.local(user, "withdraw-" + UUID.randomUUID() + "@test.com",
                passwordEncoder.encode(PASSWORD));
        identity.markEmailVerified(Instant.now());
        identityRepository.saveAndFlush(identity);
        tokens = tokenService.issue(userId);
    }

    @AfterEach
    void tearDown() {
        RedisTestCleaner.clearRateLimits(redis);
        refreshTokenStore.deleteAllOf(userId);
    }

    @Test
    void 탈퇴하면_사용자와_하위_데이터가_모두_지워지고_토큰이_폐기되며_쿠키가_지워진다() throws Exception {
        consentRepository.save(UserConsent.agree(userRepository.getReferenceById(userId), ConsentType.TERMS_OF_SERVICE, "test"));
        profileService.save(userId, new ProfileRequest(LocalDate.of(2000, 1, 1), "1121500000", EmploymentStatus.JOB_SEEKING,
                null, null, null, null, null, null, null,
                new ProfileRequest.SpecialTargets(ProfileInputStatus.PROVIDED, Set.of(SpecialTarget.SME_EMPLOYEE))));
        assertThat(count("user_profile_special_targets")).isEqualTo(1);
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, '탈퇴테스트', 'NATIONWIDE', 'ALWAYS_OPEN')""", policyId);
        jdbc.update("INSERT INTO saved_policies (user_id, policy_id) VALUES (?, ?)", userId, policyId);
        applicationService.start(userId, policyId);
        assertThat(count("policy_applications")).isEqualTo(1);
        jdbc.update("INSERT INTO user_condition_answers (user_id, text_hash, answer) VALUES (?, ?, 'APPLIES')",
                userId, "a".repeat(64));

        withdraw(PASSWORD)
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class, userId)).isZero();
        for (String table : new String[] {"user_auth_identities", "user_consents", "user_profiles", "saved_policies",
                "policy_applications", "user_profile_special_targets", "user_condition_answers"}) {
            assertThat(count(table)).as(table).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM policies WHERE id = ?", Long.class, policyId)).isEqualTo(1);
        assertThatThrownBy(() -> tokenService.rotate(tokens.refreshToken()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    @Test
    void 비밀번호가_틀리면_401이_아닌_400이고_데이터는_그대로이며_5번_틀리면_잠긴다() throws Exception {
        for (int i = 0; i < 5; i++) {
            withdraw("Wrong0pass!").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class, userId)).isEqualTo(1);

        withdraw(PASSWORD).andExpect(status().isTooManyRequests());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class, userId)).isEqualTo(1);
    }

    @Test
    void 로그인하지_않으면_거부한다() throws Exception {
        mvc.perform(post("/api/auth/withdraw").contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\": \"%s\"}".formatted(PASSWORD))).andExpect(status().isUnauthorized());
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Long.class, userId);
    }

    private ResultActions withdraw(String password) throws Exception {
        return mvc.perform(post("/api/auth/withdraw")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\": \"%s\"}".formatted(password)));
    }

    @Test
    void 탈퇴한_뒤_남은_액세스_토큰은_401이다() throws Exception {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, '탈퇴토큰', 'NATIONWIDE', 'ALWAYS_OPEN')""", policyId);
        long conditionId = jdbc.queryForObject("""
                WITH g AS (INSERT INTO eligibility_rule_groups (policy_version_id, logical_operator, sort_order)
                           SELECT id, 'AND', 0 FROM policy_versions WHERE policy_id = ? RETURNING id)
                INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
                SELECT id, 'OTHER', '추가 자격: 무주택 청년', true, 0 FROM g RETURNING id""", Long.class, policyId);
        withdraw(PASSWORD).andExpect(status().isNoContent());

        String profile = """
                {"dateOfBirth": "2000-01-01", "residenceRegionCode": "1121500000", "employmentStatus": "STUDENT"}""";
        for (MockHttpServletRequestBuilder request : List.of(
                get("/api/users/me"),
                put("/api/users/me/saved-policies/{id}", policyId),
                put("/api/users/me/profile").contentType(MediaType.APPLICATION_JSON).content(profile),
                put("/api/users/me/consents/ai-transfer"),
                put("/api/policies/{p}/conditions/{c}/answer", policyId, conditionId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"APPLIES\"}"))) {
            mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }
}
