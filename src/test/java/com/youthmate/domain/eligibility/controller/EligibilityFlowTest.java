package com.youthmate.domain.eligibility.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.youthmate.domain.eligibility.dto.EligibilitySummary;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.entity.ConditionQuestionText;
import com.youthmate.domain.eligibility.repository.ConditionQuestionTextRepository;
import com.youthmate.domain.eligibility.service.EligibilityService;
import com.youthmate.domain.policy.enums.ExtractionStatus;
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
import org.springframework.http.MediaType;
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
    @Autowired ConditionQuestionTextRepository textRepository;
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
                // 나이와 취업 상태만 남는다. OR가 충족이면 충족하지 못한 원문 대안은 기록하지 않는다
                .andExpect(jsonPath("$.conditions.length()").value(2))
                .andExpect(jsonPath("$.profileRevision").value(1));

        em.flush();
        assertThat(count("SELECT count(*) FROM eligibility_assessments WHERE user_id = ?")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM assessment_condition_results r
                JOIN eligibility_assessments a ON a.id = r.assessment_id WHERE a.user_id = ?""")).isEqualTo(2);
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
    void 여러_정책의_내_판정을_한_번에_돌려주고_프로필이_없으면_빈_목록이다() throws Exception {
        long tooOld = policy("나이초과", "NATIONWIDE");
        ageRule(tooOld, 19, 20);
        long noRules = policy("조건없음", "NATIONWIDE");
        group(versionId(noRules), null, "AND", 0);

        mvc.perform(auth(get("/api/users/me/eligibility/statuses")).param("policyIds", jobPolicy + "," + tooOld))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        Map<Long, String> byPolicy = eligibilityService.myResults(userId, List.of(jobPolicy, tooOld, noRules)).stream()
                .collect(Collectors.toMap(r -> r.policyId(), r -> r.result() + (r.openToAll() ? "/open" : "")));
        assertThat(byPolicy).containsExactlyInAnyOrderEntriesOf(Map.of(
                jobPolicy, "ELIGIBLE", tooOld, "INELIGIBLE", noRules, "ELIGIBLE/open"));
    }

    @Test
    void 여러_정책의_내_판정은_50건까지만_받는다() throws Exception {
        String ids = java.util.stream.LongStream.rangeClosed(1, 51).mapToObj(String::valueOf).collect(Collectors.joining(","));

        mvc.perform(auth(get("/api/users/me/eligibility/statuses")).param("policyIds", ids))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 내_판정_목록의_결과별_개수는_필터와_상관없이_전체를_센다() {
        long tooOld = policy("나이초과", "NATIONWIDE");
        ageRule(tooOld, 19, 20);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        var unfiltered = eligibilityService.list(userId, null, true, 0, 1);
        var eligibleOnly = eligibilityService.list(userId, List.of(AssessmentStatus.ELIGIBLE), true, 0, 1);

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

        Map<Long, AssessmentStatus> results = eligibilityService.list(userId, null, true, 0, Integer.MAX_VALUE).items().stream()
                .collect(Collectors.toMap(EligibilitySummary::policyId, EligibilitySummary::result));

        assertThat(results).containsEntry(seoul, AssessmentStatus.ELIGIBLE)
                .containsEntry(gwangjinOrSuwon, AssessmentStatus.ELIGIBLE)
                .containsEntry(suwonOnly, AssessmentStatus.INELIGIBLE)
                .containsEntry(exceptGwangjin, AssessmentStatus.INELIGIBLE)
                .containsEntry(exceptSuwon, AssessmentStatus.ELIGIBLE);
    }

    @Test
    void 내_판정_목록은_같은_모집_상태_안에서_마감_임박_순이고_예정은_시작_순_마감된_정책은_최근_마감_순이다() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        long closedOld = periodPolicy("마감순-지난지난", today.minusDays(70), today.minusDays(60));
        long openLater = periodPolicy("마감순-나중", today.minusDays(1), today.plusDays(30));
        long closedRecent = periodPolicy("마감순-지난최근", today.minusDays(10), today.minusDays(3));
        long openSoon = periodPolicy("마감순-임박", today.minusDays(1), today.plusDays(3));
        long always = policy("마감순-상시", "NATIONWIDE");
        long startLater = periodPolicy("마감순-예정나중", today.plusDays(20), today.plusDays(25));
        long startSoon = periodPolicy("마감순-예정먼저", today.plusDays(2), today.plusDays(60));
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        List<Long> order = eligibilityService.list(userId, null, true, 0, Integer.MAX_VALUE).items().stream()
                .filter(i -> i.title().startsWith("판정테스트-마감순-")).map(EligibilitySummary::policyId).toList();

        assertThat(order).containsExactly(openSoon, openLater, always, startSoon, startLater, closedRecent, closedOld);
    }

    @Test
    void 내_판정_목록은_기본으로_마감을_목록과_개수에서_빼고_기간_미정은_남기며_includeClosed로_포함한다() throws Exception {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        long closed = periodPolicy("마감제외-지난", today.minusDays(10), today.minusDays(3));
        long open = periodPolicy("마감제외-진행", today.minusDays(1), today.plusDays(3));
        long upcoming = periodPolicy("마감제외-예정", today.plusDays(3), today.plusDays(9));
        long undecided = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, '판정테스트-마감제외-미정', 'NATIONWIDE', 'TO_BE_ANNOUNCED')""", undecided);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        var hidden = eligibilityService.list(userId, null, false, 0, Integer.MAX_VALUE);
        var all = eligibilityService.list(userId, null, true, 0, Integer.MAX_VALUE);

        assertThat(hidden.items()).extracting(EligibilitySummary::policyId).doesNotContain(closed)
                .contains(open, upcoming, undecided);
        assertThat(hidden.items()).extracting(EligibilitySummary::applicationStatus)
                .doesNotContain(com.youthmate.domain.policy.enums.ApplicationStatus.CLOSED);
        assertThat(all.items()).extracting(EligibilitySummary::policyId).contains(closed);
        // 개수는 보이는 목록과 같은 기준이고, 마감이 아닌 정책의 순서는 그대로다
        assertThat(hidden.counts().values().stream().mapToLong(Long::longValue).sum()).isEqualTo(hidden.totalCount());
        assertThat(all.totalCount() - hidden.totalCount()).isEqualTo(all.items().stream()
                .filter(i -> i.applicationStatus() == com.youthmate.domain.policy.enums.ApplicationStatus.CLOSED).count());
        assertThat(hidden.items()).isEqualTo(all.items().stream()
                .filter(i -> i.applicationStatus() != com.youthmate.domain.policy.enums.ApplicationStatus.CLOSED).toList());

        mvc.perform(auth(get("/api/users/me/eligibility")).param("size", "100"))
                .andExpect(jsonPath("$.totalCount").value((int) hidden.totalCount()));
        mvc.perform(auth(get("/api/users/me/eligibility")).param("includeClosed", "true").param("size", "100"))
                .andExpect(jsonPath("$.totalCount").value((int) all.totalCount()));
        mvc.perform(auth(get("/api/users/me/eligibility")).param("includeClosed", "x")).andExpect(status().isBadRequest());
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

    @Test
    void 원문_조건에_답하면_저장되고_덮어쓰고_지울_수_있으며_결과는_확인_필요_그대로다() throws Exception {
        long policyId = otherPolicy("답변", "추가 자격: 부모와 따로 사는 무주택 청년");
        long condition = otherConditionIds(policyId).getFirst();
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        assess(policyId).andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.selfCheck").doesNotExist())
                .andExpect(jsonPath("$.conditions[1].questionKind").value("CONDITION"))
                .andExpect(jsonPath("$.conditions[1].exclusion").value(false))
                .andExpect(jsonPath("$.conditions[1].userAnswer").doesNotExist())
                .andExpect(jsonPath("$.conditions[0].questionKind").doesNotExist());

        answer(policyId, condition, "APPLIES").andExpect(status().isNoContent());
        assess(policyId).andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.conditions[1].result").value("MANUAL_REVIEW"))
                .andExpect(jsonPath("$.conditions[1].userAnswer").value("APPLIES"))
                .andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));

        answer(policyId, condition, "NOT_APPLIES").andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM user_condition_answers WHERE user_id = ?")).isEqualTo(1);
        assess(policyId).andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.conditions[1].userAnswer").value("NOT_APPLIES"))
                .andExpect(jsonPath("$.selfCheck").value("SOME_DENIED"));

        answer(policyId, condition, "UNSURE").andExpect(status().isNoContent());
        assess(policyId).andExpect(jsonPath("$.selfCheck").doesNotExist());

        mvc.perform(auth(delete("/api/policies/{p}/conditions/{c}/answer", policyId, condition)))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM user_condition_answers WHERE user_id = ?")).isZero();
        assess(policyId).andExpect(jsonPath("$.conditions[1].userAnswer").doesNotExist());
    }

    @Test
    void 판정이_확인_필요가_아니면_저장된_답이_있어도_질문과_본인_확인을_내리지_않는다() throws Exception {
        long policyId = policy("충족질문없음", "NATIONWIDE");
        long or = group(versionId(policyId), null, "OR", 0);
        long employment = jdbc.queryForObject("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, sort_order)
                VALUES (?, 'EMPLOYMENT_STATUS', 'IN', 0) RETURNING id""", Long.class, or);
        jdbc.update("INSERT INTO eligibility_condition_values (condition_id, value_code) VALUES (?, 'JOB_SEEKING')",
                employment);
        otherCondition(or, "추가 자격: 졸업예정자", 1);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        answer(policyId, otherConditionIds(policyId).getFirst(), "NOT_APPLIES").andExpect(status().isNoContent());
        assess(policyId).andExpect(jsonPath("$.result").value("ELIGIBLE"))
                .andExpect(jsonPath("$.selfCheck").doesNotExist())
                .andExpect(jsonPath("$.conditions[1].questionKind").doesNotExist())
                .andExpect(jsonPath("$.conditions[1].exclusion").doesNotExist())
                .andExpect(jsonPath("$.conditions[1].userAnswer").doesNotExist());
    }

    @Test
    void 제외_대상_조건은_해당_안_됨이_충족_쪽이다() throws Exception {
        long policyId = otherPolicy("제외", "참여 제외 대상: 현직 공무원");
        long condition = otherConditionIds(policyId).getFirst();
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        answer(policyId, condition, "NOT_APPLIES").andExpect(status().isNoContent());
        assess(policyId).andExpect(jsonPath("$.conditions[1].questionKind").value("EXCLUSION"))
                .andExpect(jsonPath("$.conditions[1].exclusion").value(true))
                .andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));
        answer(policyId, condition, "APPLIES");
        assess(policyId).andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.selfCheck").value("SOME_DENIED"));
    }

    @Test
    void 확인한_조건이_있어도_다른_원문_조건에_답하지_않았으면_본인_확인이_아니다() throws Exception {
        long policyId = otherPolicy("두조건", "추가 자격: 무주택 청년", "추가 자격: 청약통장 가입자");
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        answer(policyId, otherConditionIds(policyId).getFirst(), "APPLIES");
        assess(policyId).andExpect(jsonPath("$.selfCheck").doesNotExist());
    }

    @Test
    void 남의_정책이나_현재_버전이_아니거나_OTHER가_아닌_조건이나_잘못된_답은_거부한다() throws Exception {
        long policyId = otherPolicy("거부", "추가 자격: 무주택 청년", "추가 자격: 공고문 참조", "추가 자격: 장애인 청년");
        List<Long> ids = otherConditionIds(policyId);
        long otherPolicyCondition = otherConditionIds(otherPolicy("남의", "추가 자격: 무주택 청년")).getFirst();
        long ageCondition = jdbc.queryForObject("""
                SELECT c.id FROM eligibility_conditions c JOIN eligibility_rule_groups g ON g.id = c.group_id
                WHERE g.policy_version_id = ? AND c.attribute_code = 'AGE'""", Long.class, versionId(policyId));
        long oldVersionCondition = ids.getFirst();
        addVersion(policyId, 2, "추가 자격: 무주택 청년");

        answer(policyId, otherPolicyCondition, "APPLIES").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONDITION_NOT_FOUND"));
        answer(policyId, oldVersionCondition, "APPLIES").andExpect(status().isNotFound());
        answer(policyId, ageCondition, "APPLIES").andExpect(status().isNotFound());
        answer(999_999_999L, oldVersionCondition, "APPLIES").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POLICY_NOT_FOUND"));

        long notAskablePolicy = otherPolicy("질문불가", "추가 자격: 공고문 참조", "추가 자격: 장애인 청년", "추가 자격: 무주택");
        List<Long> kinds = otherConditionIds(notAskablePolicy);
        answer(notAskablePolicy, kinds.get(0), "APPLIES").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONDITION_ANSWER_NOT_STORABLE"));
        answer(notAskablePolicy, kinds.get(1), "APPLIES").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONDITION_ANSWER_NOT_STORABLE"));
        answer(notAskablePolicy, kinds.get(2), "MAYBE").andExpect(status().isBadRequest());
        mvc.perform(auth(put("/api/policies/{p}/conditions/{c}/answer", notAskablePolicy, kinds.get(2)))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(put("/api/policies/{p}/conditions/{c}/answer", notAskablePolicy, kinds.get(2))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\": \"APPLIES\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(count("SELECT count(*) FROM user_condition_answers WHERE user_id = ?")).isZero();

        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        assess(notAskablePolicy).andExpect(jsonPath("$.conditions[1].questionKind").value("NOT_ASKABLE"))
                .andExpect(jsonPath("$.conditions[2].questionKind").value("SENSITIVE"));
    }

    @Test
    void 같은_원문이면_다른_정책과_새_버전의_조건에도_답이_적용된다() throws Exception {
        String text = "추가 자격: 부모와 따로 사는 무주택 청년";
        long first = otherPolicy("원문공유1", text);
        long second = otherPolicy("원문공유2", text);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        answer(first, otherConditionIds(first).getFirst(), "APPLIES").andExpect(status().isNoContent());
        assess(second).andExpect(jsonPath("$.conditions[1].userAnswer").value("APPLIES"))
                .andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));

        addVersion(first, 2, text);
        assess(first).andExpect(jsonPath("$.conditions[0].userAnswer").value("APPLIES"))
                .andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));
    }

    @Test
    void 민감_조건의_답은_요청_본문으로만_받아_계산하고_저장하지_않는다() throws Exception {
        long policyId = otherPolicy("민감", "추가 자격: 기초생활수급자 청년", "추가 자격: 무주택 청년");
        List<Long> ids = otherConditionIds(policyId);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        answer(policyId, ids.get(1), "APPLIES");

        assessWith(policyId, "{\"%d\": \"APPLIES\"}".formatted(ids.get(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.conditions[1].questionKind").value("SENSITIVE"))
                .andExpect(jsonPath("$.conditions[1].userAnswer").value("APPLIES"))
                .andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));
        assertThat(count("SELECT count(*) FROM user_condition_answers WHERE user_id = ?")).isEqualTo(1);
        assess(policyId).andExpect(jsonPath("$.conditions[1].userAnswer").doesNotExist())
                .andExpect(jsonPath("$.selfCheck").doesNotExist());

        // 민감 조건이 아닌 조건의 일시 답은 무시한다
        answer(policyId, ids.get(1), "UNSURE");
        assessWith(policyId, "{\"%d\": \"APPLIES\", \"%d\": \"APPLIES\"}".formatted(ids.get(0), ids.get(1)))
                .andExpect(jsonPath("$.conditions[2].userAnswer").value("UNSURE"))
                .andExpect(jsonPath("$.selfCheck").doesNotExist());
        assessWith(policyId, "{\"%d\": \"NOT_APPLIES\"}".formatted(ids.get(0)))
                .andExpect(jsonPath("$.selfCheck").value("SOME_DENIED"));
        assessWith(policyId, "{\"%d\": \"MAYBE\"}".formatted(ids.get(0))).andExpect(status().isBadRequest());
    }

    @Test
    void 답은_저장된_판정과_조건별_결과를_바꾸지_않는다() throws Exception {
        long policyId = otherPolicy("판정불변", "추가 자격: 무주택 청년");
        long condition = otherConditionIds(policyId).getFirst();
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        answer(policyId, condition, "NOT_APPLIES");
        assess(policyId).andExpect(jsonPath("$.selfCheck").value("SOME_DENIED"));
        answer(policyId, condition, "APPLIES");
        assess(policyId).andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));

        em.flush();
        assertThat(jdbc.queryForList("SELECT result_status FROM eligibility_assessments WHERE user_id = ?",
                String.class, userId)).containsExactly("NEEDS_REVIEW");
        assertThat(jdbc.queryForObject("""
                SELECT r.result FROM assessment_condition_results r
                JOIN eligibility_assessments a ON a.id = r.assessment_id
                WHERE a.user_id = ? AND r.eligibility_condition_id = ?""", String.class, userId, condition))
                .isEqualTo("MANUAL_REVIEW");
        assertThat(eligibilityService.list(userId, null, true, 0, Integer.MAX_VALUE).items().stream()
                .filter(i -> i.policyId() == policyId).map(EligibilitySummary::result))
                .containsExactly(AssessmentStatus.NEEDS_REVIEW);
    }

    @Test
    void 질문에는_표시_문장과_원문이_들어가고_표시_문장은_캐시_없으면_규칙_정리_결과다() throws Exception {
        String cached = "추가 자격: 부모와 따로 사는 무주택 청년 " + java.util.UUID.randomUUID();
        String fallback = "- 연 소득 5천만원 이하 " + java.util.UUID.randomUUID();
        String exclusion = "참여 제외 대상:\r\n○ 재학생 " + java.util.UUID.randomUUID();
        String sensitive = "지원대상: ❍ 장애인 " + java.util.UUID.randomUUID();
        long policyId = otherPolicy("표시문장", cached, fallback, exclusion, sensitive);
        textRepository.save(ConditionQuestionText.of(sha256(cached),
                "부모와 따로 사는 무주택 청년인가요?", ExtractionStatus.ACCEPTED, "m", "v1"));
        textRepository.save(ConditionQuestionText.of(sha256(fallback),
                "", ExtractionStatus.FALLBACK, "m", "v1"));
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);

        // 캐시 읽기는 AI 설정(기본 꺼짐)과 무관하게 동작한다
        assess(policyId)
                .andExpect(jsonPath("$.conditions[1].displayText").value("부모와 따로 사는 무주택 청년인가요?"))
                .andExpect(jsonPath("$.conditions[1].sourceText").value(cached))
                .andExpect(jsonPath("$.conditions[2].displayText").value(fallback.substring(2)))
                .andExpect(jsonPath("$.conditions[2].sourceText").value(fallback))
                .andExpect(jsonPath("$.conditions[3].displayText").value(exclusion.replace("\r", "").replace("○ ", "")))
                .andExpect(jsonPath("$.conditions[4].displayText").value(sensitive.substring(sensitive.indexOf('장'))))
                .andExpect(jsonPath("$.conditions[4].sourceText").value(sensitive))
                .andExpect(jsonPath("$.conditions[0].displayText").doesNotExist())
                .andExpect(jsonPath("$.conditions[0].sourceText").doesNotExist());
    }

    private static String sha256(String text) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private ResultActions answer(long policyId, long conditionId, String answer) throws Exception {
        return mvc.perform(auth(put("/api/policies/{p}/conditions/{c}/answer", policyId, conditionId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"answer\": \"%s\"}".formatted(answer)));
    }

    private ResultActions assessWith(long policyId, String body) throws Exception {
        return mvc.perform(auth(post("/api/policies/{id}/eligibility", policyId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // 나이(충족) + 원문 조건들을 AND로 묶은 정책
    private long otherPolicy(String title, String... texts) {
        long policyId = policy(title, "NATIONWIDE");
        ageRule(policyId, 19, 34);
        long root = jdbc.queryForObject("SELECT id FROM eligibility_rule_groups WHERE policy_version_id = ?",
                Long.class, versionId(policyId));
        for (int i = 0; i < texts.length; i++) {
            otherCondition(root, texts[i], i + 1);
        }
        return policyId;
    }

    private void otherCondition(long groupId, String text, int sortOrder) {
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
                VALUES (?, 'OTHER', ?, true, ?)""", groupId, text, sortOrder);
    }

    private void addVersion(long policyId, int versionNo, String text) {
        long version = jdbc.queryForObject("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, ?, '판정테스트-새버전', 'NATIONWIDE', 'ALWAYS_OPEN') RETURNING id""", Long.class, policyId, versionNo);
        otherCondition(group(version, null, "AND", 0), text, 0);
    }

    // 현재(최신) 버전의 OTHER 조건 ID를 정렬 순서대로
    private List<Long> otherConditionIds(long policyId) {
        return jdbc.queryForList("""
                SELECT c.id FROM eligibility_conditions c JOIN eligibility_rule_groups g ON g.id = c.group_id
                WHERE g.policy_version_id = (SELECT id FROM policy_versions WHERE policy_id = ? ORDER BY version_no DESC LIMIT 1)
                  AND c.attribute_code = 'OTHER' ORDER BY c.sort_order""", Long.class, policyId);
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

    @Test
    void 이미_충족한_묶음에_가려진_조건의_옛_답은_본인_확인에_넣지_않는다() throws Exception {
        long policyId = otherPolicy("가려진답", "추가 자격: 무주택 청년");
        long root = jdbc.queryForObject("SELECT id FROM eligibility_rule_groups WHERE policy_version_id = ?",
                Long.class, versionId(policyId));
        long or = group(versionId(policyId), root, "OR", 2);
        long employment = jdbc.queryForObject("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, sort_order)
                VALUES (?, 'EMPLOYMENT_STATUS', 'IN', 0) RETURNING id""", Long.class, or);
        jdbc.update("INSERT INTO eligibility_condition_values (condition_id, value_code) VALUES (?, 'JOB_SEEKING')",
                employment);
        otherCondition(or, "추가 자격: 창업 준비 청년", 5);
        saveProfile(GWANGJIN, EmploymentStatus.JOB_SEEKING);
        List<Long> conditions = otherConditionIds(policyId);

        answer(policyId, conditions.get(1), "NOT_APPLIES").andExpect(status().isNoContent());
        assess(policyId).andExpect(jsonPath("$.result").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.selfCheck").doesNotExist());
        answer(policyId, conditions.get(0), "APPLIES").andExpect(status().isNoContent());
        assess(policyId).andExpect(jsonPath("$.selfCheck").value("ALL_CONFIRMED"));
    }
}
