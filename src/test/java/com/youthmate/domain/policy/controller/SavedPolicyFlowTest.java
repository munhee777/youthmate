package com.youthmate.domain.policy.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.TokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class SavedPolicyFlowTest {

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository userRepository;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    MockMvc mvc;

    private Long userId;
    private String token;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        userId = userRepository.saveAndFlush(User.create()).getId();
        token = tokenService.issue(userId).accessToken();
    }

    @AfterEach
    void tearDown() {
        refreshTokenStore.deleteAllOf(userId);
    }

    @Test
    void 저장하면_목록에_나오고_여러_번_저장해도_한_번만_남는다() throws Exception {
        long policyId = policy("관심A");

        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", policyId))).andExpect(status().isNoContent());
        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", policyId))).andExpect(status().isNoContent());

        mvc.perform(auth(get("/api/users/me/saved-policies")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.items[0].id").value(policyId))
                .andExpect(jsonPath("$.items[0].title").value("관심A"))
                .andExpect(jsonPath("$.items[0].applicationStatus").value("OPEN"))
                .andExpect(jsonPath("$.items[0].archived").value(false))
                .andExpect(jsonPath("$.items[0].savedAt").isNotEmpty());
    }

    @Test
    void 해제하면_목록에서_빠지고_없는_것을_해제해도_204() throws Exception {
        long policyId = policy("관심B");
        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", policyId)));

        mvc.perform(auth(delete("/api/users/me/saved-policies/{id}", policyId))).andExpect(status().isNoContent());
        mvc.perform(auth(delete("/api/users/me/saved-policies/{id}", policyId))).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/users/me/saved-policies"))).andExpect(jsonPath("$.totalCount").value(0));
    }

    @Test
    void 최근_저장한_순서로_보여준다() throws Exception {
        long first = policy("먼저");
        long second = policy("나중");
        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", first)));
        jdbc.update("UPDATE saved_policies SET created_at = now() - interval '1 hour' WHERE policy_id = ?", first);
        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", second)));

        mvc.perform(auth(get("/api/users/me/saved-policies")))
                .andExpect(jsonPath("$.items[*].title").value(contains("나중", "먼저")));
    }

    @Test
    void 저장해_둔_정책이_보관되면_숨기지_않고_archived로_표시한다() throws Exception {
        long policyId = policy("곧종료");
        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", policyId)));
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", policyId);

        mvc.perform(auth(get("/api/users/me/saved-policies")))
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.items[0].archived").value(true));
    }

    @Test
    void 없거나_보관된_정책은_저장할_수_없고_로그인이_필요하다() throws Exception {
        long archived = policy("이미종료");
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", archived);

        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", 999_999_999L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POLICY_NOT_FOUND"));
        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", archived))).andExpect(status().isNotFound());
        mvc.perform(put("/api/users/me/saved-policies/{id}", archived)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_policies WHERE user_id = ?", Long.class, userId))
                .isZero();
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private long policy(String title) {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, ?, 'NATIONWIDE', 'ALWAYS_OPEN')""", policyId, title);
        return policyId;
    }
}
