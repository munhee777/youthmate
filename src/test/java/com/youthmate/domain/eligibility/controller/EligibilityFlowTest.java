package com.youthmate.domain.eligibility.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.youthmate.domain.eligibility.dto.EligibilitySummary;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.service.EligibilityService;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.ProfileService;
import com.youthmate.domain.user.service.TokenService;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class EligibilityFlowTest {

    private static final String GWANGJIN = "1121500000";
    private static final String SUWON = "4111000000";

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired UserRepository userRepository;
    @Autowired ProfileService profileService;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    @Autowired EligibilityService eligibilityService;
    MockMvc mvc;

    private Long userId;
    private String token;
    private long jobPolicy;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        userId = userRepository.saveAndFlush(User.create()).getId();
        token = tokenService.issue(userId).accessToken();
        jobPolicy = jobSeekerPolicy();
    }

    @AfterEach
    void tearDown() {
        refreshTokenStore.deleteAllOf(userId);
    }

    @Test
    void 조건을_모두_충족하면_ELIGIBLE이고_판정과_조건별_결과가_저장된다() throws Exception {
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        assess(jobPolicy)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("ELIGIBLE"))
                .andExpect(jsonPath("$.region.result").value("SATISFIED"))
                .andExpect(jsonPath("$.conditions.length()").value(3))
                .andExpect(jsonPath("$.profileRevision").value(1));

        em.flush();
        assertThat(count("SELECT count(*) FROM eligibility_assessments WHERE user_id = ?")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM assessment_condition_results r
                JOIN eligibility_assessments a ON a.id = r.assessment_id WHERE a.user_id = ?""")).isEqualTo(3);
    }

    @Test
    void 같은_프로필로_다시_판정하면_행을_갱신하고_프로필이_바뀌면_새_이력이_생긴다() throws Exception {
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        assess(jobPolicy).andExpect(jsonPath("$.result").value("ELIGIBLE"));
        assess(jobPolicy).andExpect(jsonPath("$.result").value("ELIGIBLE"));
        em.flush();
        assertThat(count("SELECT count(*) FROM eligibility_assessments WHERE user_id = ?")).isEqualTo(1);

        saveProfile(GWANGJIN, EmploymentStatus.STUDENT);
        assess(jobPolicy)
                .andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.profileRevision").value(2));
        em.flush();
        assertThat(count("SELECT count(*) FROM eligibility_assessments WHERE user_id = ?")).isEqualTo(2);
    }

    @Test
    void 대상_지역이_아니면_INELIGIBLE이고_지역_사유를_알려준다() throws Exception {
        long seoulOnly = policy("서울한정", "INCLUDED_REGIONS");
        target(seoulOnly, "1100000000");
        ageRule(seoulOnly, 19, 34);
        saveProfile(SUWON, EmploymentStatus.JOB_SEEKING);

        assess(seoulOnly)
                .andExpect(jsonPath("$.result").value("INELIGIBLE"))
                .andExpect(jsonPath("$.region.result").value("FAILED"))
                .andExpect(jsonPath("$.region.reason").value("REGION_NOT_TARGETED"));
    }

    @Test
    void 판정의_조건_ID는_정책_상세의_조건_ID와_맞춰_볼_수_있다() throws Exception {
        saveProfile(GWANGJIN, EmploymentStatus.STUDENT);
        String ageConditionId = String.valueOf(jdbc.queryForObject("""
                SELECT c.id FROM eligibility_conditions c JOIN eligibility_rule_groups g ON g.id = c.group_id
                JOIN policy_versions v ON v.id = g.policy_version_id
                WHERE v.policy_id = ? AND c.attribute_code = 'AGE'""", Long.class, jobPolicy));

        mvc.perform(get("/api/policies/{id}", jobPolicy))
                .andExpect(jsonPath("$.eligibility.items[0].id").value(Long.parseLong(ageConditionId)));
        assess(jobPolicy)
                .andExpect(jsonPath("$.conditions[0].conditionId").value(Long.parseLong(ageConditionId)))
                .andExpect(jsonPath("$.conditions[1].result").value("FAILED"))
                .andExpect(jsonPath("$.conditions[2].result").value("MANUAL_REVIEW"));
    }

    @Test
    void 내_판정_목록은_결과로_거르고_충족이_먼저_나온다() throws Exception {
        long tooOld = policy("나이초과", "NATIONWIDE");
        ageRule(tooOld, 19, 20);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        mvc.perform(auth(get("/api/users/me/eligibility")).param("result", "ELIGIBLE").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].policyId").value(hasItem((int) jobPolicy)))
                .andExpect(jsonPath("$.items[*].policyId").value(not(hasItem((int) tooOld))))
                .andExpect(jsonPath("$.items[*].result").value(not(hasItem("INELIGIBLE"))));
        mvc.perform(auth(get("/api/users/me/eligibility")).param("size", "100"))
                .andExpect(jsonPath("$.items[0].result").value("ELIGIBLE"));
    }

    @Test
    void 내_판정_목록의_결과별_개수는_필터와_상관없이_전체를_센다() {
        long tooOld = policy("나이초과", "NATIONWIDE");
        ageRule(tooOld, 19, 20);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        var unfiltered = eligibilityService.list(userId, null, 0, 1);
        var eligibleOnly = eligibilityService.list(userId, List.of(AssessmentStatus.ELIGIBLE), 0, 1);

        assertThat(unfiltered.counts()).containsOnlyKeys(AssessmentStatus.values());
        assertThat(unfiltered.counts().values().stream().mapToLong(Long::longValue).sum()).isEqualTo(unfiltered.totalCount());
        assertThat(unfiltered.counts().get(AssessmentStatus.INELIGIBLE)).isPositive();
        assertThat(eligibleOnly.counts()).isEqualTo(unfiltered.counts());
        assertThat(eligibleOnly.totalCount()).isEqualTo(unfiltered.counts().get(AssessmentStatus.ELIGIBLE));
    }

    @Test
    void 내_판정_목록의_지역_판정은_시군구와_상위_시도_모두로_맞춘다() {
        long seoul = regionPolicy("서울", "INCLUDED_REGIONS", "1100000000");
        long gwangjinOrSuwon = regionPolicy("광진수원", "INCLUDED_REGIONS", GWANGJIN, SUWON);
        long suwonOnly = regionPolicy("수원", "INCLUDED_REGIONS", SUWON);
        long exceptGwangjin = regionPolicy("광진제외", "EXCLUDED_REGIONS", GWANGJIN);
        long exceptSuwon = regionPolicy("수원제외", "EXCLUDED_REGIONS", SUWON);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        Map<Long, AssessmentStatus> results = eligibilityService.list(userId, null, 0, Integer.MAX_VALUE).items().stream()
                .collect(Collectors.toMap(EligibilitySummary::policyId, EligibilitySummary::result));

        assertThat(results).containsEntry(seoul, AssessmentStatus.ELIGIBLE)
                .containsEntry(gwangjinOrSuwon, AssessmentStatus.ELIGIBLE)
                .containsEntry(suwonOnly, AssessmentStatus.INELIGIBLE)
                .containsEntry(exceptGwangjin, AssessmentStatus.INELIGIBLE)
                .containsEntry(exceptSuwon, AssessmentStatus.ELIGIBLE);
    }

    @Test
    void 내_판정_목록은_같은_모집_상태_안에서_마감_임박_순이고_마감된_정책은_최근_마감_순이다() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        long closedOld = periodPolicy("마감순-지난지난", today.minusDays(70), today.minusDays(60));
        long openLater = periodPolicy("마감순-나중", today.minusDays(1), today.plusDays(30));
        long closedRecent = periodPolicy("마감순-지난최근", today.minusDays(10), today.minusDays(3));
        long openSoon = periodPolicy("마감순-임박", today.minusDays(1), today.plusDays(3));
        long always = policy("마감순-상시", "NATIONWIDE");
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        List<Long> order = eligibilityService.list(userId, null, 0, Integer.MAX_VALUE).items().stream()
                .filter(i -> i.title().startsWith("판정테스트-마감순-")).map(EligibilitySummary::policyId).toList();

        assertThat(order).containsExactly(openSoon, openLater, always, closedRecent, closedOld);
    }

    private long periodPolicy(String title, LocalDate start, LocalDate end) {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type,
                                             application_start_date, application_end_date)
                VALUES (?, 1, ?, 'NATIONWIDE', 'FIXED_PERIOD', ?, ?)""", policyId, "판정테스트-" + title, start, end);
        return policyId;
    }

    @Test
    void 특화_대상은_해당한다고_답하면_충족이고_답하지_않았으면_확인_필요다() throws Exception {
        long soldierPolicy = policy("군인", "NATIONWIDE");
        long or = group(versionId(soldierPolicy), null, "OR", 0);
        long special = jdbc.queryForObject("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, sort_order)
                VALUES (?, 'SPECIAL_TARGET', 'IN', 0) RETURNING id""", Long.class, or);
        jdbc.update("INSERT INTO eligibility_condition_values (condition_id, value_code) VALUES (?, 'SOLDIER')", special);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
                VALUES (?, 'OTHER', '특화 대상: 군인', true, 1)""", or);

        saveProfile(GWANGJIN, EmploymentStatus.EMPLOYED);
        assess(soldierPolicy).andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.conditions[0].result").value("UNKNOWN"));

        profileService.save(userId, new ProfileRequest(LocalDate.of(2000, 1, 1), GWANGJIN, EmploymentStatus.EMPLOYED,
                null, null, null, null, null, null, null,
                new ProfileRequest.SpecialTargets(ProfileInputStatus.PROVIDED, Set.of(SpecialTarget.SOLDIER))));
        assess(soldierPolicy).andExpect(jsonPath("$.result").value("ELIGIBLE"));
    }

    @Test
    void 프로필이_없거나_로그인하지_않았거나_정책이_없으면_거부한다() throws Exception {
        assess(jobPolicy).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROFILE_NOT_FOUND"));
        mvc.perform(get("/api/policies/{id}/eligibility", jobPolicy)).andExpect(status().isUnauthorized());
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        assess(999_999_999L).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("POLICY_NOT_FOUND"));
    }

    private ResultActions assess(long policyId) throws Exception {
        return mvc.perform(auth(get("/api/policies/{id}/eligibility", policyId)));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder auth(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private void saveProfile(String regionCode, EmploymentStatus status) {
        profileService.save(userId, new ProfileRequest(LocalDate.of(2000, 1, 1), regionCode, status, null, null, null, null, null, null, null, null));
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class, userId);
    }

    private long jobSeekerPolicy() {
        long policyId = policy("구직자", "NATIONWIDE");
        long version = versionId(policyId);
        long root = group(version, null, "AND", 0);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, value_number,
                    value_number_upper, reference_date_rule, sort_order)
                VALUES (?, 'AGE', 'BETWEEN', 15, 34, 'EVALUATION_DATE', 0)""", root);
        long or = group(version, root, "OR", 1);
        long employment = jdbc.queryForObject("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, sort_order)
                VALUES (?, 'EMPLOYMENT_STATUS', 'IN', 0) RETURNING id""", Long.class, or);
        jdbc.update("INSERT INTO eligibility_condition_values (condition_id, value_code) VALUES (?, 'JOB_SEEKING')",
                employment);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
                VALUES (?, 'OTHER', '졸업예정자 등 확인', true, 1)""", or);
        return policyId;
    }

    private void ageRule(long policyId, int min, int max) {
        long root = group(versionId(policyId), null, "AND", 0);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, value_number,
                    value_number_upper, reference_date_rule, sort_order)
                VALUES (?, 'AGE', 'BETWEEN', ?, ?, 'EVALUATION_DATE', 0)""", root, min, max);
    }

    private long regionPolicy(String title, String scope, String... regionCodes) {
        long policyId = policy(title, scope);
        for (String code : regionCodes) {
            target(policyId, code);
        }
        ageRule(policyId, 19, 34);
        return policyId;
    }

    private long policy(String title, String scope) {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, ?, ?, 'ALWAYS_OPEN')""", policyId, "판정테스트-" + title, scope);
        return policyId;
    }

    private long versionId(long policyId) {
        return jdbc.queryForObject("SELECT id FROM policy_versions WHERE policy_id = ?", Long.class, policyId);
    }

    private void target(long policyId, String regionCode) {
        jdbc.update("""
                INSERT INTO policy_version_region_targets (policy_version_id, region_id)
                SELECT ?, id FROM regions WHERE code = ?""", versionId(policyId), regionCode);
    }

    private long group(long versionId, Long parentId, String operator, int sortOrder) {
        return jdbc.queryForObject("""
                INSERT INTO eligibility_rule_groups (policy_version_id, parent_group_id, logical_operator, sort_order)
                VALUES (?, ?, ?, ?) RETURNING id""", Long.class, versionId, parentId, operator, sortOrder);
    }
}
