package com.youthmate.domain.application.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class ApplicationFlowTest {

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
    void 신청을_시작하면_현재_버전으로_준비_중_기록과_생성_이력이_생긴다() throws Exception {
        long policyId = policy("신청A");
        long v2 = addVersion(policyId, 2, "신청A 2차");

        start(policyId)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith("/api/users/me/applications/"
                        + jdbc.queryForObject("SELECT max(id) FROM policy_applications", Long.class))))
                .andExpect(jsonPath("$.application.policyId").value(policyId))
                .andExpect(jsonPath("$.application.policyVersionId").value(v2))
                .andExpect(jsonPath("$.application.title").value("신청A 2차"))
                .andExpect(jsonPath("$.application.status").value("PREPARING"))
                .andExpect(jsonPath("$.application.submittedAt").value(nullValue()))
                .andExpect(jsonPath("$.application.applicationStatus").value("OPEN"))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].previousStatus").value(nullValue()))
                .andExpect(jsonPath("$.history[0].newStatus").value("PREPARING"));
    }

    @Test
    void 상태를_바꾸면_이력이_쌓이고_허용되지_않은_전이는_409() throws Exception {
        long id = startAndGetId(policy("신청B"));

        changeStatus(id, "{\"status\":\"SUBMITTED\",\"submittedAt\":\"2026-11-01T09:00:00Z\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.application.submittedAt").value("2026-11-01T09:00:00Z"));
        changeStatus(id, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());
        changeStatus(id, "{\"status\":\"WITHDRAWN\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        mvc.perform(auth(get("/api/users/me/applications/{id}", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.status").value("APPROVED"))
                .andExpect(jsonPath("$.history[*].newStatus").value(contains("PREPARING", "SUBMITTED", "APPROVED")))
                .andExpect(jsonPath("$.history[2].previousStatus").value("SUBMITTED"));
    }

    @Test
    void 신청_상세도_사이트_홈과_안내_화면_주소를_구분해_준다() throws Exception {
        long policyId = policy("신청링크");
        jdbc.update("UPDATE policy_versions SET application_url = 'https://www.a.kr', "
                + "application_method = '온라인 신청 https://a.kr/apply/3' WHERE policy_id = ?", policyId);
        long id = startAndGetId(policyId);

        mvc.perform(auth(get("/api/users/me/applications/{id}", id)))
                .andExpect(jsonPath("$.application.applicationUrl").value(nullValue()))
                .andExpect(jsonPath("$.application.siteUrl").value("https://www.a.kr"))
                .andExpect(jsonPath("$.application.noticeUrl").value("https://a.kr/apply/3"));
    }

    @Test
    void 선정_결과를_정정해_제출_전으로_되돌리면_제출_시각이_지워진다() throws Exception {
        long id = startAndGetId(policy("신청B2"));

        changeStatus(id, "{\"status\":\"SUBMITTED\",\"submittedAt\":\"2026-11-01T09:00:00Z\"}").andExpect(status().isOk());
        changeStatus(id, "{\"status\":\"REJECTED\"}").andExpect(status().isOk());
        changeStatus(id, "{\"status\":\"PREPARING\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.status").value("PREPARING"))
                .andExpect(jsonPath("$.application.submittedAt").value(nullValue()));
    }

    @Test
    void 같은_정책에_진행_중인_신청이_있으면_끝난_신청을_진행_중으로_정정할_수_없다() throws Exception {
        long policyId = policy("정정충돌");
        long first = startAndGetId(policyId);
        changeStatus(first, "{\"status\":\"SUBMITTED\",\"submittedAt\":\"2026-11-01T09:00:00Z\"}").andExpect(status().isOk());
        changeStatus(first, "{\"status\":\"REJECTED\"}").andExpect(status().isOk());
        startAndGetId(policyId);

        changeStatus(first, "{\"status\":\"PREPARING\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_IN_PROGRESS"));
        changeStatus(first, "{\"status\":\"SUBMITTED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_IN_PROGRESS"));
        mvc.perform(auth(get("/api/users/me/applications/{id}", first)))
                .andExpect(jsonPath("$.application.status").value("REJECTED"));
    }

    @Test
    void 제출_시각이_없거나_미래면_400이고_잘못된_상태값도_400() throws Exception {
        long id = startAndGetId(policy("신청C"));

        changeStatus(id, "{\"status\":\"SUBMITTED\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SUBMITTED_AT"));
        changeStatus(id, "{\"status\":\"SUBMITTED\",\"submittedAt\":\"2999-01-01T00:00:00Z\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SUBMITTED_AT"));
        changeStatus(id, "{\"status\":\"DONE\"}").andExpect(status().isBadRequest());
        changeStatus(id, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void 진행_중인_신청이_있으면_409이고_끝난_뒤에는_다시_시작할_수_있다() throws Exception {
        long policyId = policy("신청D");
        long first = startAndGetId(policyId);

        start(policyId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("APPLICATION_IN_PROGRESS"));
        addVersion(policyId, 2, "신청D 2차");
        start(policyId).andExpect(status().isConflict());

        changeStatus(first, "{\"status\":\"WITHDRAWN\"}").andExpect(status().isOk());
        start(policyId).andExpect(status().isCreated());
    }

    @Test
    void 정책별_내_활동은_관심_저장과_진행_중인_신청을_알려준다() throws Exception {
        long policyId = policy("활동");
        activity(policyId)
                .andExpect(jsonPath("$.saved").value(false))
                .andExpect(jsonPath("$.activeApplicationId").value(nullValue()));

        mvc.perform(auth(put("/api/users/me/saved-policies/{id}", policyId))).andExpect(status().isNoContent());
        long id = startAndGetId(policyId);
        activity(policyId)
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.activeApplicationId").value(id));

        changeStatus(id, "{\"status\":\"WITHDRAWN\"}").andExpect(status().isOk());
        activity(policyId).andExpect(jsonPath("$.activeApplicationId").value(nullValue()));
        mvc.perform(get("/api/users/me/policies/{id}/activity", policyId)).andExpect(status().isUnauthorized());
    }

    @Test
    void 보관된_정책은_404이고_마감된_정책은_시작할_수_있다() throws Exception {
        long archived = policy("종료사업");
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", archived);
        long closed = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type,
                                             application_start_date, application_end_date)
                VALUES (?, 1, '마감정책', 'NATIONWIDE', 'FIXED_PERIOD', DATE '2025-01-01', DATE '2025-01-31')""", closed);

        start(archived).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("POLICY_NOT_FOUND"));
        start(999_999_999L).andExpect(status().isNotFound());
        start(closed).andExpect(status().isCreated()).andExpect(jsonPath("$.application.applicationStatus").value("CLOSED"));
    }

    @Test
    void 목록은_최신순이고_상태로_거른다() throws Exception {
        long older = startAndGetId(policy("먼저"));
        jdbc.update("UPDATE policy_applications SET created_at = now() - interval '1 hour' WHERE id = ?", older);
        long newer = startAndGetId(policy("나중"));
        changeStatus(newer, "{\"status\":\"WITHDRAWN\"}");

        mvc.perform(auth(get("/api/users/me/applications")))
                .andExpect(jsonPath("$.totalCount").value(2))
                .andExpect(jsonPath("$.items[*].title").value(contains("나중", "먼저")));
        mvc.perform(auth(get("/api/users/me/applications").param("status", "PREPARING", "SUBMITTED")))
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.items[0].id").value(older));
    }

    @Test
    void 다른_사용자의_신청은_404이고_로그인이_필요하다() throws Exception {
        long id = startAndGetId(policy("남의것"));
        Long otherId = userRepository.saveAndFlush(User.create()).getId();
        String otherToken = tokenService.issue(otherId).accessToken();

        mvc.perform(get("/api/users/me/applications/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
        mvc.perform(patch("/api/users/me/applications/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"WITHDRAWN\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/users/me/applications")).andExpect(status().isUnauthorized());
        refreshTokenStore.deleteAllOf(otherId);
    }

    private ResultActions start(long policyId) throws Exception {
        return mvc.perform(auth(post("/api/users/me/applications"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"policyId\":" + policyId + "}"));
    }

    private long startAndGetId(long policyId) throws Exception {
        String body = start(policyId).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.application.id")).longValue();
    }

    private ResultActions activity(long policyId) throws Exception {
        return mvc.perform(auth(get("/api/users/me/policies/{id}/activity", policyId))).andExpect(status().isOk());
    }

    private ResultActions changeStatus(long id, String json) throws Exception {
        return mvc.perform(auth(patch("/api/users/me/applications/{id}/status", id))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private long policy(String title) {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        addVersion(policyId, 1, title);
        return policyId;
    }

    private long addVersion(long policyId, int versionNo, String title) {
        return jdbc.queryForObject("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, ?, ?, 'NATIONWIDE', 'ALWAYS_OPEN') RETURNING id""", Long.class, policyId, versionNo, title);
    }

    @Test
    void 제출일이_DB에_담을_수_없는_먼_과거면_400이다() throws Exception {
        long id = startAndGetId(policy("먼과거"));

        changeStatus(id, "{\"status\":\"SUBMITTED\",\"submittedAt\":\"-9999-01-01T00:00:00Z\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SUBMITTED_AT"));
    }
}
