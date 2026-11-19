package com.youthmate.domain.application.controller;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.TokenService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class ChecklistFlowTest {

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository userRepository;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    MockMvc mvc;

    private Long userId;
    private String token;
    private long policyId;
    private long[] items;
    private long applicationId;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        userId = userRepository.saveAndFlush(User.create()).getId();
        token = tokenService.issue(userId).accessToken();
        policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        long versionId = version(1);
        items = new long[] {
                item(versionId, "PROCEDURE", "자격 조건과 신청 방법 확인", 0),
                item(versionId, "DOCUMENT", "주민등록초본", 1),
                item(versionId, "PROCEDURE", "공식 신청처에서 신청", 2)};
        String body = mvc.perform(auth(post("/api/users/me/applications"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"policyId\":" + policyId + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        applicationId = ((Number) JsonPath.read(body, "$.application.id")).longValue();
    }

    @AfterEach
    void tearDown() {
        refreshTokenStore.deleteAllOf(userId);
    }

    @Test
    void 항목을_순서대로_보여주고_체크와_해제를_여러_번_해도_결과가_같다() throws Exception {
        mvc.perform(auth(get(checklistUrl())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(3))
                .andExpect(jsonPath("$.completedCount").value(0))
                .andExpect(jsonPath("$.items[*].title").value(Matchers.contains(
                        "자격 조건과 신청 방법 확인", "주민등록초본", "공식 신청처에서 신청")))
                .andExpect(jsonPath("$.items[1].itemType").value("DOCUMENT"));

        mvc.perform(auth(put(itemUrl(items[1])))).andExpect(status().isNoContent());
        mvc.perform(auth(put(itemUrl(items[1])))).andExpect(status().isNoContent());
        mvc.perform(auth(get(checklistUrl())))
                .andExpect(jsonPath("$.completedCount").value(1))
                .andExpect(jsonPath("$.items[1].completedAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].completedAt").value(Matchers.nullValue()));

        mvc.perform(auth(delete(itemUrl(items[1])))).andExpect(status().isNoContent());
        mvc.perform(auth(delete(itemUrl(items[1])))).andExpect(status().isNoContent());
        mvc.perform(auth(get(checklistUrl()))).andExpect(jsonPath("$.completedCount").value(0));
    }

    @Test
    void 정책이_새_버전이_되어도_신청은_시작한_버전의_항목만_쓴다() throws Exception {
        long newItem = item(version(2), "DOCUMENT", "새 서류", 0);

        mvc.perform(auth(put(itemUrl(newItem))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHECKLIST_ITEM_NOT_FOUND"));
        mvc.perform(auth(get(checklistUrl()))).andExpect(jsonPath("$.totalCount").value(3));
    }

    @Test
    void 끝난_신청은_바꿀_수_없고_다른_사용자의_신청은_404() throws Exception {
        mvc.perform(auth(patch("/api/users/me/applications/{id}/status", applicationId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"WITHDRAWN\"}")).andExpect(status().isOk());
        mvc.perform(auth(put(itemUrl(items[0]))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_FINISHED"));
        mvc.perform(auth(get(checklistUrl()))).andExpect(status().isOk());

        Long otherId = userRepository.saveAndFlush(User.create()).getId();
        String other = tokenService.issue(otherId).accessToken();
        mvc.perform(get(checklistUrl()).header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
        refreshTokenStore.deleteAllOf(otherId);
    }

    private String checklistUrl() {
        return "/api/users/me/applications/" + applicationId + "/checklist";
    }

    private String itemUrl(long itemId) {
        return checklistUrl() + "/" + itemId;
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private long version(int versionNo) {
        return jdbc.queryForObject("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, ?, '체크리스트 정책', 'NATIONWIDE', 'ALWAYS_OPEN') RETURNING id""", Long.class, policyId, versionNo);
    }

    private long item(long versionId, String type, String title, int order) {
        return jdbc.queryForObject("""
                INSERT INTO policy_checklist_items (policy_version_id, item_type, title, sort_order)
                VALUES (?, ?, ?, ?) RETURNING id""", Long.class, versionId, type, title, order);
    }
}
