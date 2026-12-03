package com.youthmate.domain.policy.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class PolicyQueryTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Seoul"));

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    private final String tag = "T" + UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void 모집_상태를_오늘_기준으로_계산하고_모집중_예정_기간미정_종료_순으로_정렬한다() throws Exception {
        policy(tag + "-상시", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy(tag + "-예정", "NATIONWIDE", "FIXED_PERIOD", TODAY.plusDays(5), TODAY.plusDays(10));
        policy(tag + "-진행", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(1), TODAY.plusDays(1));
        policy(tag + "-종료", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(10), TODAY.minusDays(5));
        policy(tag + "-공고예정", "NATIONWIDE", "TO_BE_ANNOUNCED", null, null);

        mvc.perform(get("/api/policies").param("keyword", tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(5))
                .andExpect(jsonPath("$.items[*].title").value(contains(
                        tag + "-진행", tag + "-상시", tag + "-예정", tag + "-공고예정", tag + "-종료")))
                .andExpect(jsonPath("$.items[*].applicationStatus").value(contains(
                        "OPEN", "OPEN", "UPCOMING", "TO_BE_ANNOUNCED", "CLOSED")));

        mvc.perform(get("/api/policies").param("keyword", tag).param("status", "OPEN"))
                .andExpect(jsonPath("$.totalCount").value(2));
        // 기간 미정은 모집 예정이 아니다
        mvc.perform(get("/api/policies").param("keyword", tag).param("status", "UPCOMING", "CLOSED"))
                .andExpect(jsonPath("$.totalCount").value(2));
        mvc.perform(get("/api/policies").param("keyword", tag).param("status", "TO_BE_ANNOUNCED"))
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.items[0].title").value(tag + "-공고예정"));
    }

    @Test
    void 지역으로_찾으면_전국과_해당_지역_대상_정책만_나온다() throws Exception {
        policy(tag + "-전국", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        long seoul = policy(tag + "-서울", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        long gyeonggi = policy(tag + "-경기", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        long gwangjin = policy(tag + "-광진", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        long exceptSeoul = policy(tag + "-서울제외", "EXCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        policy(tag + "-미상", "UNSPECIFIED", "ALWAYS_OPEN", null, null);
        target(seoul, "1100000000");
        target(gyeonggi, "4100000000");
        target(gwangjin, "1121500000");
        target(exceptSeoul, "1100000000");

        mvc.perform(get("/api/policies").param("keyword", tag).param("regionCode", "1121500000"))
                .andExpect(jsonPath("$.items[*].title").value(containsInAnyOrder(
                        tag + "-전국", tag + "-서울", tag + "-광진", tag + "-미상")));
        mvc.perform(get("/api/policies").param("keyword", tag).param("regionCode", "1100000000"))
                .andExpect(jsonPath("$.items[*].title").value(containsInAnyOrder(
                        tag + "-전국", tag + "-서울", tag + "-광진", tag + "-미상")));
        mvc.perform(get("/api/policies").param("keyword", tag).param("regionCode", "4111000000"))
                .andExpect(jsonPath("$.items[*].title").value(containsInAnyOrder(
                        tag + "-전국", tag + "-경기", tag + "-서울제외", tag + "-미상")));
    }

    @Test
    void 분류로_찾고_분류별_정책_수를_센다() throws Exception {
        long housingBefore = categoryCount("HOUSING");
        long house = policy(tag + "-주거", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        long both = policy(tag + "-일자리교육", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy(tag + "-분류없음", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        category(house, "HOUSING");
        category(both, "JOB");
        category(both, "EDUCATION");

        mvc.perform(get("/api/policies").param("keyword", tag).param("category", "HOUSING"))
                .andExpect(jsonPath("$.items[*].title").value(contains(tag + "-주거")))
                .andExpect(jsonPath("$.items[0].categories").value(contains("HOUSING")));
        mvc.perform(get("/api/policies").param("keyword", tag).param("category", "EDUCATION", "HOUSING"))
                .andExpect(jsonPath("$.totalCount").value(2));
        mvc.perform(get("/api/policies/{id}", both))
                .andExpect(jsonPath("$.categories").value(contains("JOB", "EDUCATION")));

        assertThat(categoryCount("HOUSING")).isEqualTo(housingBefore + 1);
        mvc.perform(get("/api/policies/categories"))
                .andExpect(jsonPath("$[*].category").value(contains(
                        "JOB", "HOUSING", "EDUCATION", "WELFARE_CULTURE", "PARTICIPATION")));
    }

    @Test
    void 페이지_크기와_번호로_나눠_조회한다() throws Exception {
        for (int i = 0; i < 5; i++) {
            policy(tag + "-" + i, "NATIONWIDE", "ALWAYS_OPEN", null, null);
        }
        mvc.perform(get("/api/policies").param("keyword", tag).param("size", "2").param("page", "2"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalCount").value(5))
                .andExpect(jsonPath("$.page").value(2));
    }

    @Test
    void 상세는_최신_버전과_지역_출처_자격_조건_트리를_보여준다() throws Exception {
        long policyId = policy(tag + "-v1", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        long v2 = version(policyId, 2, tag + "-v2", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        targetVersion(v2, "1100000000");
        long source = jdbc.queryForObject("""
                INSERT INTO policy_sources (policy_id, source_code, external_policy_id, source_url, last_checked_at)
                VALUES (?, 'MANUAL', ?, 'https://example.com', now()) RETURNING id""", Long.class, policyId, tag);
        jdbc.update("INSERT INTO policy_version_sources (policy_version_id, policy_source_id, is_primary) VALUES (?, ?, true)",
                v2, source);
        long root = group(v2, null, "AND", 0);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, value_number,
                    value_number_upper, reference_date_rule, sort_order)
                VALUES (?, 'AGE', 'BETWEEN', 19, 34, 'EVALUATION_DATE', 0)""", root);
        long or = group(v2, root, "OR", 1);
        long employment = jdbc.queryForObject("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, sort_order)
                VALUES (?, 'EMPLOYMENT_STATUS', 'IN', 0) RETURNING id""", Long.class, or);
        jdbc.update("INSERT INTO eligibility_condition_values (condition_id, value_code) VALUES (?, 'JOB_SEEKING')", employment);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
                VALUES (?, 'OTHER', '단기근로자 포함', true, 1)""", or);

        mvc.perform(get("/api/policies/{id}", policyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNo").value(2))
                .andExpect(jsonPath("$.title").value(tag + "-v2"))
                .andExpect(jsonPath("$.regions[0].name").value("서울특별시"))
                .andExpect(jsonPath("$.sources[0].primarySource").value(true))
                .andExpect(jsonPath("$.eligibility.operator").value("AND"))
                .andExpect(jsonPath("$.eligibility.items[0].attribute").value("AGE"))
                .andExpect(jsonPath("$.eligibility.items[0].valueUpper").value(34))
                .andExpect(jsonPath("$.eligibility.items[1].type").value("GROUP"))
                .andExpect(jsonPath("$.eligibility.items[1].operator").value("OR"))
                .andExpect(jsonPath("$.eligibility.items[1].items[0].values[0]").value("JOB_SEEKING"))
                .andExpect(jsonPath("$.eligibility.items[1].items[1].sourceExcerpt").value("단기근로자 포함"));
    }

    @Test
    void 보관된_정책은_목록과_상세에서_빠진다() throws Exception {
        long policyId = policy(tag + "-보관", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", policyId);

        mvc.perform(get("/api/policies").param("keyword", tag)).andExpect(jsonPath("$.totalCount").value(0));
        mvc.perform(get("/api/policies/{id}", policyId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POLICY_NOT_FOUND"));
    }

    @Test
    void 잘못된_지역_코드와_페이지_크기는_거부한다() throws Exception {
        mvc.perform(get("/api/policies").param("regionCode", "9999999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REGION_NOT_FOUND"));
        mvc.perform(get("/api/policies").param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/policies").param("status", "WRONG")).andExpect(status().isBadRequest());
    }

    private long policy(String title, String scope, String periodType, LocalDate start, LocalDate end) {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        version(policyId, 1, title, scope, periodType, start, end);
        return policyId;
    }

    private long version(long policyId, int no, String title, String scope, String periodType,
                         LocalDate start, LocalDate end) {
        return jdbc.queryForObject("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type,
                    application_start_date, application_end_date)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id""", Long.class,
                policyId, no, title, scope, periodType, start == null ? null : Date.valueOf(start),
                end == null ? null : Date.valueOf(end));
    }

    private long latestVersionId(long policyId) {
        return jdbc.queryForObject("SELECT max(id) FROM policy_versions WHERE policy_id = ?", Long.class, policyId);
    }

    private void target(long policyId, String regionCode) {
        targetVersion(latestVersionId(policyId), regionCode);
    }

    private void targetVersion(long versionId, String regionCode) {
        jdbc.update("""
                INSERT INTO policy_version_region_targets (policy_version_id, region_id)
                SELECT ?, id FROM regions WHERE code = ?""", versionId, regionCode);
    }

    private void category(long policyId, String code) {
        jdbc.update("INSERT INTO policy_categories (policy_id, category_code) VALUES (?, ?)", policyId, code);
    }

    private long categoryCount(String code) throws Exception {
        String body = mvc.perform(get("/api/policies/categories")).andReturn().getResponse().getContentAsString();
        return JsonPath.<List<Integer>>read(body, "$[?(@.category == '%s')].count".formatted(code)).getFirst();
    }

    private long group(long versionId, Long parentId, String operator, int sortOrder) {
        return jdbc.queryForObject("""
                INSERT INTO eligibility_rule_groups (policy_version_id, parent_group_id, logical_operator, sort_order)
                VALUES (?, ?, ?, ?) RETURNING id""", Long.class, versionId, parentId, operator, sortOrder);
    }
}
