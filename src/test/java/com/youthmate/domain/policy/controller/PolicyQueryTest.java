package com.youthmate.domain.policy.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.youthmate.domain.eligibility.repository.EligibilityQueryMapper;
import com.youthmate.domain.policy.dto.SimilarPolicyRow;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.service.ProfileService;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.RegionScopeType;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import com.youthmate.domain.policy.dto.AiSearchResponse;
import com.youthmate.domain.policy.search.AiSearchProperties;
import com.youthmate.domain.policy.search.AiSearchService;
import com.youthmate.domain.region.service.RegionService;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.AiConsentService;
import com.youthmate.domain.user.service.TokenService;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.global.ratelimit.RateLimiter;
import com.youthmate.support.RedisTestCleaner;
import java.sql.Date;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {"youthmate.ai-search.enabled=true", "youthmate.ai-search.timeout=300ms",
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.connection-timeout=20000"})
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class PolicyQueryTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Seoul"));

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired UserRepository userRepository;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    @Autowired AiConsentService aiConsentService;
    @Autowired PolicyQueryMapper policyQueryMapper;
    @Autowired RegionService regionService;
    @Autowired RateLimiter rateLimiter;
    // 실제 OpenAI를 부르지 않는다
    @MockitoBean EmbeddingModel embeddingModel;
    @MockitoSpyBean EligibilityQueryMapper eligibilityMapper;
    @Autowired ProfileService profileService;
    MockMvc mvc;
    Long userId;

    private final String tag = "T" + UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        RedisTestCleaner.clearRateLimits(redis);
    }

    @AfterEach
    void tearDown() {
        if (userId != null) {
            refreshTokenStore.deleteAllOf(userId);
        }
        RedisTestCleaner.clearRateLimits(redis);
    }

    @Test
    void 신청_주소가_사이트_홈이면_구분하고_이_정책의_안내_화면을_함께_준다() throws Exception {
        String ref = "https://youth.example.go.kr/policy/view?id=7";
        // 신청 주소, 신청 방법 글, 참고 주소1 → 신청·홈·안내 주소
        expectLinks("https://a.go.kr/apply/form.do?id=1", null, ref, "https://a.go.kr/apply/form.do?id=1", null, ref);
        expectLinks("https://www.a.go.kr", null, ref, null, "https://www.a.go.kr", ref);
        expectLinks("https://www.a.go.kr/YouthPolicy/index.do", null, "https://www.a.go.kr/main.tc",
                null, "https://www.a.go.kr/YouthPolicy/index.do", null);
        expectLinks("https://www.a.go.kr/youth/", "네이버 폼 신청 (https://naver.me/G7NYhNhY)", ref,
                null, "https://www.a.go.kr/youth/", "https://naver.me/G7NYhNhY");
        // 쿼리가 있으면 index.do여도 특정 화면이다
        expectLinks("https://a.go.kr/index.do?menu_id=3", null, null, "https://a.go.kr/index.do?menu_id=3", null, null);
        expectLinks("www.kosaf.go.kr", null, "youth.a.kr/notice/12", null, "http://www.kosaf.go.kr", "http://youth.a.kr/notice/12");
        expectLinks("전화문의", "방문 접수", "-", null, null, null);
        // 쿼리나 경로가 붙었어도 기관 첫 화면인 주소
        expectLinks("https://www.kosaf.go.kr/ko/main.do?currentMain=1", null, ref, null, "https://www.kosaf.go.kr/ko/main.do?currentMain=1", ref);
        expectLinks("https://www.arko.or.kr/main/arko", null, ref, null, "https://www.arko.or.kr/main/arko", ref);
        expectLinks("https://www.a.kr/main/rentSubsidy", null, ref, "https://www.a.kr/main/rentSubsidy", null, ref);
        expectLinks("https://young.a.go.kr/index.nm?menuCd=37", null, ref, "https://young.a.go.kr/index.nm?menuCd=37", null, ref);
        // 번호로 끝나는 깊은 경로는 끝이 /여도 특정 화면이고, 빈 해시는 홈이다
        expectLinks("https://a.or.kr/contents/business/3/", null, null, "https://a.or.kr/contents/business/3/", null, null);
        expectLinks("https://www.a.ac.kr/KNU/index.do#", null, ref, null, "https://www.a.ac.kr/KNU/index.do#", ref);
        expectLinks("https://young.a.go.kr/young", null, ref, null, "https://young.a.go.kr/young", ref);
        expectLinks("https://forms.gle/abcdefg", null, ref, "https://forms.gle/abcdefg", null, ref);
        expectLinks(null, null, "https://gbyouth.go.kr/policy/list.tc?mn=2379&pageNo=5069", null, null, null);
        expectLinks(null, null, "https://gbyouth.go.kr/policy/list.tc?mn=2379&searchPolicyNm=abc", null, null,
                "https://gbyouth.go.kr/policy/list.tc?mn=2379&searchPolicyNm=abc");
        expectLinks("https://www.daegu.go.kr/YouthPolicy/index.do?menu_id=00939141", null, ref, null, null, ref);
        // 안내 주소가 신청 폼이면 신청 주소로 쓴다
        expectLinks(null, null, "https://forms.gle/abcdefg", "https://forms.gle/abcdefg", null, "https://forms.gle/abcdefg");
        expectLinks("https://a.kr/v.cs?act=view&amp;id=2", null, null, "https://a.kr/v.cs?act=view&id=2", null, null);
        // 글 속 주소는 호스트가 깨졌거나 영상이면 쓰지 않는다
        expectLinks("https://thehyuil.co.kr/", "신청: https://thehyuil/co.kr", ref, null, "https://thehyuil.co.kr/", ref);
        expectLinks(null, "안내 영상 https://www.youtube.com/watch?v=abcd", ref, null, null, ref);

        long gov24 = registered(tag, "지원", "2026-01-01 00:00:00");
        jdbc.update("UPDATE policy_sources SET source_code = 'GOV24', source_url = 'https://plus.gov.kr/dtl?svcId=1' WHERE policy_id = ?", gov24);
        mvc.perform(get("/api/policies/" + gov24)).andExpect(jsonPath("$.noticeUrl").value("https://plus.gov.kr/dtl?svcId=1"));
        // 다른 주소가 없으면 온통청년도 출처의 상세 화면으로 안내한다
        long youthCenter = registered(tag, "지원", "2026-01-01 00:00:00");
        jdbc.update("UPDATE policy_sources SET source_url = 'https://www.youthcenter.go.kr/ythPlcyDetail/1' WHERE policy_id = ?", youthCenter);
        mvc.perform(get("/api/policies/" + youthCenter))
                .andExpect(jsonPath("$.applicationUrl").value(nullValue()))
                .andExpect(jsonPath("$.noticeUrl").value("https://www.youthcenter.go.kr/ythPlcyDetail/1"));
        // 출처가 없어도 신청 주소는 나온다
        long noSource = policy(tag, "NATIONWIDE", "ALWAYS_OPEN", null, null);
        jdbc.update("UPDATE policy_versions SET application_url = 'https://a.kr/apply/1' WHERE policy_id = ?", noSource);
        mvc.perform(get("/api/policies/" + noSource)).andExpect(jsonPath("$.applicationUrl").value("https://a.kr/apply/1"));
    }

    @Test
    void 상시_모집은_온통청년_원본의_사업_종료일을_함께_준다() throws Exception {
        expectBusinessEnd("ALWAYS_OPEN", "20261231", "2026-12-31");
        // 없는 날짜나 빈 값이 와도 상세는 열린다
        expectBusinessEnd("ALWAYS_OPEN", "20261331", null);
        expectBusinessEnd("ALWAYS_OPEN", "        ", null);
        expectBusinessEnd("TO_BE_ANNOUNCED", "20261231", null);
    }

    @Test
    void 사업_종료일은_목록과_AI_검색과_관심_정책에도_나온다() throws Exception {
        long similar = registered(tag, "지원1", "2026-01-01 00:00:00");
        long named = registered(tag, "지원2", "2026-01-01 00:00:00");
        for (long id : new long[] {similar, named}) {
            jdbc.update("UPDATE policy_sources SET raw_payload = jsonb_build_object('bizPrdEndYmd', '20261231') WHERE policy_id = ?", id);
        }
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(similar, near(0));

        mvc.perform(get("/api/policies").param("keyword", tag))
                .andExpect(jsonPath("$.items[*].businessEndDate").value(contains("2026-12-31", "2026-12-31")));
        aiSearch(token, tag)
                .andExpect(jsonPath("$.items[0].businessEndDate").value("2026-12-31"))
                .andExpect(jsonPath("$.keywordMatches[*].businessEndDate").value(contains("2026-12-31")));
        jdbc.update("INSERT INTO saved_policies (user_id, policy_id) VALUES (?, ?)", userId, similar);
        mvc.perform(get("/api/users/me/saved-policies").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.items[0].businessEndDate").value("2026-12-31"));
    }

    private void expectBusinessEnd(String periodType, String raw, String expected) throws Exception {
        long id = registered(tag, "지원", "2026-01-01 00:00:00");
        jdbc.update("UPDATE policy_versions SET application_period_type = ? WHERE policy_id = ?", periodType, id);
        jdbc.update("UPDATE policy_sources SET raw_payload = jsonb_build_object('bizPrdEndYmd', ?::text) WHERE policy_id = ?", raw, id);
        mvc.perform(get("/api/policies/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.businessEndDate").value(expected));
    }

    private void expectLinks(String applicationUrl, String method, String ref, String apply, String site, String notice)
            throws Exception {
        long id = registered(tag, "지원", "2026-01-01 00:00:00");
        jdbc.update("UPDATE policy_versions SET application_url = ?, application_method = ? WHERE policy_id = ?",
                applicationUrl, method, id);
        jdbc.update("UPDATE policy_sources SET raw_payload = jsonb_build_object('refUrlAddr1', ?::text) WHERE policy_id = ?", ref, id);
        mvc.perform(get("/api/policies/" + id))
                .andExpect(jsonPath("$.applicationUrl").value(apply))
                .andExpect(jsonPath("$.siteUrl").value(site))
                .andExpect(jsonPath("$.noticeUrl").value(notice));
    }

    @Test
    void 같은_정책이_다시_등록되면_목록에는_나중에_등록된_것만_나오고_옛_정책_상세는_그대로_열린다() throws Exception {
        long categoryBefore = categoryCount("HOUSING");
        long old = registered(tag + "-지원 사업 (센터)", "상담 지원", "2026-10-02 09:00:00");
        long latest = registered(tag + "-지원사업(센터)", "상담\n지원", "2026-10-29 09:00:00");
        // 먼저 저장됐어도 등록일이 늦으면 남는다
        long recent = registered(tag + "-장학금", "등록금 지원", "2026-09-18 21:30:14");
        registered(tag + "-장학금", "등록금 지원", "2025-05-18 13:24:49");
        // 지원 내용이 다르거나 비어 있으면 다른 정책으로 본다
        long other = registered(tag + "-장학금", "생활비 지원", "2025-05-18 13:24:49");
        long blank1 = registered(tag + "-내용 없음", "", "2026-01-01 00:00:00");
        long blank2 = registered(tag + "-내용 없음", "", "2026-01-02 00:00:00");
        for (long id : List.of(old, latest)) {
            category(id, "HOUSING");
        }

        mvc.perform(get("/api/policies").param("keyword", tag))
                .andExpect(jsonPath("$.totalCount").value(5))
                .andExpect(jsonPath("$.items[*].id").value(containsInAnyOrder(
                        (int) latest, (int) recent, (int) other, (int) blank1, (int) blank2)));
        assertThat(categoryCount("HOUSING")).isEqualTo(categoryBefore + 1);
        assertThat(eligibilityMapper.findCurrentVersions(null, TODAY)).extracting(v -> v.policyId())
                .contains(latest).doesNotContain(old);
        mvc.perform(get("/api/policies/" + old)).andExpect(status().isOk());
        assertThat(eligibilityMapper.findCurrentVersions(old, TODAY)).hasSize(1);

        // 새 등록본이 사라지면 옛 정책이 다시 나온다
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", latest);
        mvc.perform(get("/api/policies").param("keyword", tag + "-지원"))
                .andExpect(jsonPath("$.items[*].id").value(contains((int) old)));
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
    void 대상_지역은_시도를_모두_담으면_시도_이름으로_일부면_첫_시군구에_시도를_붙여_보여준다() throws Exception {
        long allSeoul = policy(tag + "-서울전체", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        jdbc.update("""
                INSERT INTO policy_version_region_targets (policy_version_id, region_id)
                SELECT ?, c.id FROM regions c JOIN regions s ON s.id = c.parent_id WHERE s.code = '1100000000'""",
                latestVersionId(allSeoul));
        long mixed = policy(tag + "-일부", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(mixed, "1121500000");
        target(mixed, "4111000000");
        target(mixed, "4113000000");
        target(mixed, "2600000000");

        mvc.perform(get("/api/policies").param("keyword", tag + "-서울전체"))
                .andExpect(jsonPath("$.items[0].regionNames").value(contains("서울특별시")));
        mvc.perform(get("/api/policies").param("keyword", tag + "-일부"))
                .andExpect(jsonPath("$.items[0].regionNames").value(contains(
                        "서울특별시 광진구", "부산광역시", "경기도 수원시", "성남시")));
        mvc.perform(get("/api/policies/{id}", mixed))
                .andExpect(jsonPath("$.regions[*].name").value(contains(
                        "서울특별시 광진구", "부산광역시", "경기도 수원시", "성남시")));
    }

    @Test
    void 모집_예정은_먼저_시작하는_순으로_나온다() throws Exception {
        policy(tag + "-늦게 시작", "NATIONWIDE", "FIXED_PERIOD", TODAY.plusDays(20), TODAY.plusDays(25));
        policy(tag + "-곧 시작", "NATIONWIDE", "FIXED_PERIOD", TODAY.plusDays(2), TODAY.plusDays(60));

        mvc.perform(get("/api/policies").param("keyword", tag).param("status", "UPCOMING"))
                .andExpect(jsonPath("$.items[*].title").value(contains(tag + "-곧 시작", tag + "-늦게 시작")));
    }

    @Test
    void 검색어는_띄어_쓴_단어를_모두_포함한_정책을_찾고_대상_지역과_기관_이름도_본다() throws Exception {
        long rent = policy(tag + " 청년 월세", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(rent, "1121500000");
        long suit = policy(tag + " 면접정장 대여", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(suit, "4300000000");
        jdbc.update("UPDATE policy_versions SET agency_name = '일자리센터' WHERE policy_id = ?", suit);
        policy(tag + " 확대 구축", "NATIONWIDE", "ALWAYS_OPEN", null, null);

        expectFound("월세 청년", rent);
        expectFound("서울 월세", rent);
        expectFound("광진구", rent);
        expectFound("청년월세", rent);
        expectFound("면접 정장", suit);
        expectFound("충북 면접정장", suit);
        expectFound("일자리센터", suit);
        // 공백을 지웠을 때만 생기는 두 글자 단어와, 한 단어라도 없는 검색어는 찾지 않는다
        expectFound("대구");
        expectFound("서울 정장");
    }

    private void expectFound(String keyword, Long... ids) throws Exception {
        String body = mvc.perform(get("/api/policies").param("keyword", "  " + tag + "  " + keyword))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Integer>>read(body, "$.items[*].id")).as(keyword)
                .extracting(Integer::longValue).containsExactlyInAnyOrder(ids);
    }

    @Test
    void 지역으로_찾으면_대상_지역을_모르는_정책은_같은_모집_상태_안에서_뒤로_간다() throws Exception {
        policy(tag + "-미상-곧마감", "UNSPECIFIED", "FIXED_PERIOD", TODAY.minusDays(1), TODAY.plusDays(1));
        policy(tag + "-전국-나중마감", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(1), TODAY.plusDays(30));
        long seoul = policy(tag + "-서울-나중마감", "INCLUDED_REGIONS", "FIXED_PERIOD", TODAY.minusDays(1), TODAY.plusDays(40));
        target(seoul, "1100000000");

        mvc.perform(get("/api/policies").param("keyword", tag).param("regionCode", "1121500000"))
                .andExpect(jsonPath("$.items[*].title").value(contains(
                        tag + "-전국-나중마감", tag + "-서울-나중마감", tag + "-미상-곧마감")));
        mvc.perform(get("/api/policies").param("keyword", tag))
                .andExpect(jsonPath("$.items[*].title").value(contains(
                        tag + "-미상-곧마감", tag + "-전국-나중마감", tag + "-서울-나중마감")));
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
    void 분야별_개수는_전체와_지금_모집_중을_나눠_센다() throws Exception {
        long countBefore = categoryCount("HOUSING");
        long openBefore = categoryCount("HOUSING", "openCount");
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        for (long id : new long[]{
                policy(tag + "-상시", "NATIONWIDE", "ALWAYS_OPEN", null, null),
                policy(tag + "-오늘까지", "NATIONWIDE", "FIXED_PERIOD", today.minusDays(1), today),
                policy(tag + "-어제까지", "NATIONWIDE", "FIXED_PERIOD", today.minusDays(9), today.minusDays(1)),
                policy(tag + "-내일부터", "NATIONWIDE", "FIXED_PERIOD", today.plusDays(1), today.plusDays(9)),
                policy(tag + "-미정", "NATIONWIDE", "TO_BE_ANNOUNCED", null, null)}) {
            category(id, "HOUSING");
        }

        assertThat(categoryCount("HOUSING")).isEqualTo(countBefore + 5);
        assertThat(categoryCount("HOUSING", "openCount")).isEqualTo(openBefore + 2);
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

    private long registered(String title, String supportContent, String registeredAt) {
        long policyId = policy(title, "NATIONWIDE", "ALWAYS_OPEN", null, null);
        long versionId = latestVersionId(policyId);
        jdbc.update("UPDATE policy_versions SET agency_name = '세종시', support_content = ? WHERE id = ?", supportContent, versionId);
        long sourceId = jdbc.queryForObject("""
                INSERT INTO policy_sources (policy_id, source_code, external_policy_id, source_url, raw_payload, last_checked_at)
                VALUES (?, 'YOUTH_CENTER', ?, 'https://example.com', jsonb_build_object('frstRegDt', ?::text), now()) RETURNING id""",
                Long.class, policyId, "dup-" + policyId, registeredAt);
        jdbc.update("INSERT INTO policy_version_sources (policy_version_id, policy_source_id, is_primary) VALUES (?, ?, true)",
                versionId, sourceId);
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
        return categoryCount(code, "count");
    }

    private long categoryCount(String code, String field) throws Exception {
        String body = mvc.perform(get("/api/policies/categories")).andReturn().getResponse().getContentAsString();
        return JsonPath.<List<Integer>>read(body, "$[?(@.category == '%s')].%s".formatted(code, field)).getFirst();
    }


    @Test
    void AI_검색은_검색어와_가까운_순으로_20개까지_보여준다(CapturedOutput output) throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        // 나중에 만든 정책일수록 가깝게 두어 id 순서와 거리 순서를 다르게 한다
        for (int i = 0; i < 21; i++) {
            embed(policy(tag + "-" + i, "NATIONWIDE", "ALWAYS_OPEN", null, null), near(20 - i));
        }

        String body = aiSearch(token, "혼자 사는 청년 월세 지원").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(20))
                .andExpect(jsonPath("$.items[0].title").value(tag + "-20"))
                .andExpect(jsonPath("$.items[0].applicationStatus").value("OPEN"))
                .andExpect(jsonPath("$.lowRelevance").value(false))
                .andReturn().getResponse().getContentAsString();
        List<String> titles = JsonPath.read(body, "$.items[*].title");
        assertThat(titles).containsExactlyElementsOf(
                IntStream.iterate(20, i -> i >= 1, i -> i - 1).mapToObj(i -> tag + "-" + i).toList());
        ArgumentCaptor<EmbeddingRequest> request = ArgumentCaptor.forClass(EmbeddingRequest.class);
        verify(embeddingModel).call(request.capture());
        assertThat(request.getValue().getInstructions()).containsExactly("혼자 사는 청년 월세 지원");
        assertThat(request.getValue().getOptions().getModel()).isEqualTo("text-embedding-3-small");
        // 검색어 원문은 로그에 남기지 않는다
        assertThat(output).contains("AI 검색: 검색어 14자").doesNotContain("혼자 사는 청년 월세 지원");
    }

    @Test
    void AI_검색에도_지역_모집_상태_분류_필터가_적용되고_보관된_정책은_빠진다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(policy(tag + "-종료", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(10), TODAY.minusDays(5)), near(0));
        long seoul = policy(tag + "-서울", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(seoul, "1100000000");
        embed(seoul, near(1));
        long archived = policy(tag + "-보관", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        embed(archived, near(1));
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", archived);
        long housing = policy(tag + "-주거", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        category(housing, "HOUSING");
        embed(housing, near(2));
        // 임베딩이 없거나 다른 모델로 만든 정책은 나오지 않는다
        policy(tag + "-임베딩없음", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        embed(policy(tag + "-다른모델", "NATIONWIDE", "ALWAYS_OPEN", null, null), near(0), "other-model");

        aiSearch(token, "월세", "includeClosed", "true").andExpect(jsonPath("$.items[0:3].title").value(contains(
                tag + "-종료", tag + "-서울", tag + "-주거")));
        aiSearch(token, "월세", "status", "OPEN").andExpect(jsonPath("$.items[0:2].title").value(contains(
                tag + "-서울", tag + "-주거")));
        aiSearch(token, "월세", "regionCode", "2600000000", "includeClosed", "true").andExpect(jsonPath("$.items[0:2].title").value(contains(
                tag + "-종료", tag + "-주거")));
        aiSearch(token, "월세", "category", "HOUSING").andExpect(jsonPath("$.items[0].title").value(tag + "-주거"));
        String body = aiSearch(token, "월세").andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title"))
                .doesNotContain(tag + "-보관", tag + "-임베딩없음", tag + "-다른모델");
    }

    @Test
    void AI_검색은_1위_거리가_멀면_관련도_낮음_표시를_하고_더_멀면_결과를_비우며_둘_다_한도를_쓴다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));

        embed(policy(tag + "-0.8", "NATIONWIDE", "ALWAYS_OPEN", null, null), atDistance(0.8f));
        aiSearch(token, "월세").andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalCount").value(0))
                .andExpect(jsonPath("$.lowRelevance").value(false));
        assertThat(rateLimiter.count(userLimitKey())).isEqualTo(1);

        embed(policy(tag + "-0.7", "NATIONWIDE", "ALWAYS_OPEN", null, null), atDistance(0.7f));
        aiSearch(token, "월세").andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value(tag + "-0.7"))
                .andExpect(jsonPath("$.items[1].title").value(tag + "-0.8"))
                .andExpect(jsonPath("$.lowRelevance").value(true));
        assertThat(rateLimiter.count(userLimitKey())).isEqualTo(2);

        embed(policy(tag + "-0.6", "NATIONWIDE", "ALWAYS_OPEN", null, null), atDistance(0.6f));
        aiSearch(token, "월세").andExpect(jsonPath("$.items[0].title").value(tag + "-0.6"))
                .andExpect(jsonPath("$.lowRelevance").value(false));
    }

    @Test
    void AI_검색은_제목에_검색어가_든_정책을_이름_검색_결과로_함께_주고_설명만_일치하면_넣지_않는다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        policy(tag + "-종료", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(10), TODAY.minusDays(5));
        policy(tag + "-모집", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        long housing = policy(tag + "-주거", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        category(housing, "HOUSING");
        long descOnly = policy("설명만-" + tag, "NATIONWIDE", "ALWAYS_OPEN", null, null);
        jdbc.update("UPDATE policy_versions SET title = '다른 이름', description = ? WHERE policy_id = ?", tag, descOnly);

        aiSearch(token, tag, "includeClosed", "true").andExpect(status().isOk())
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(tag + "-모집", tag + "-주거", tag + "-종료")))
                .andExpect(jsonPath("$.keywordMatches[0].applicationStatus").value("OPEN"));
        aiSearch(token, tag, "category", "HOUSING")
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(tag + "-주거")));
        aiSearch(token, tag, "status", "CLOSED")
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(tag + "-종료")));
        // 문장형 검색어는 제목에 들어 있지 않아 비고 AI 결과는 그대로다
        embed(policy(tag + "-임베딩", "NATIONWIDE", "ALWAYS_OPEN", null, null), near(0));
        aiSearch(token, tag + " 문장처럼 긴 검색어").andExpect(jsonPath("$.keywordMatches").isEmpty())
                .andExpect(jsonPath("$.items[0].title").value(tag + "-임베딩"))
                .andExpect(jsonPath("$.totalCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        assertThat(rateLimiter.count(userLimitKey())).isEqualTo(4);
    }

    @Test
    void 이름_검색_결과에서_AI_결과와_겹치는_정책은_빼고도_5건까지_채운다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        for (int i = 0; i < 26; i++) {
            embed(policy(tag + "-" + i, "NATIONWIDE", "ALWAYS_OPEN", null, null), near(i));
        }

        String body = aiSearch(token, tag).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(
                        tag + "-20", tag + "-21", tag + "-22", tag + "-23", tag + "-24")))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title")).doesNotContain(tag + "-20");
    }

    @Test
    void 이름_검색은_검색어의_와일드카드를_문자_그대로_찾는다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        policy(tag + "-일반", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy(tag + "_밑줄", "NATIONWIDE", "ALWAYS_OPEN", null, null);

        // 실제 정책 중에는 제목에 %가 있는 것도 있어, 나온 정책이 모두 %를 담고 내 정책은 없는지 본다
        String body = aiSearch(token, "%").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.keywordMatches[*].title"))
                .allMatch(title -> title.contains("%")).noneMatch(title -> title.startsWith(tag));
        aiSearch(token, tag + "_").andExpect(jsonPath("$.keywordMatches[*].title").value(contains(tag + "_밑줄")));
    }

    @Test
    void AI_결과가_없어도_이름_검색_결과는_채운다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(policy(tag + "-먼", "NATIONWIDE", "ALWAYS_OPEN", null, null), atDistance(0.8f));

        aiSearch(token, tag).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(tag + "-먼")));
    }

    @Test
    void 이름_검색이_실패해도_AI_결과는_정상이고_검색어는_로그에_남기지_않는다(CapturedOutput output) {
        consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        PolicyQueryMapper mapper = mock(PolicyQueryMapper.class);
        when(mapper.findSimilarPolicies(any())).thenReturn(List.of(new SimilarPolicyRow(1L, "정책", null,
                RegionScopeType.NATIONWIDE, null, null, ApplicationStatus.OPEN, null, null, null, 0.1)));
        when(mapper.findKeywordMatches(any())).thenThrow(new IllegalStateException("비밀검색어 SQL 오류"));
        AiSearchService service = new AiSearchService(embeddingModel, mapper, regionService, aiConsentService,
                rateLimiter, new AiSearchProperties(true, "text-embedding-3-small", 100, 100, 30, 3000,
                Duration.ofSeconds(5), 0.65, 0.75));

        AiSearchResponse response = service.search(userId, "비밀검색어", null, null, null, false, false);

        assertThat(response.items()).hasSize(1);
        assertThat(response.keywordMatches()).isEmpty();
        assertThat(output).contains("AI 검색 제목 검색 실패: IllegalStateException").doesNotContain("비밀검색어");
    }

    @Test
    void AI_검색_기준은_필터를_적용한_결과의_1위다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(policy(tag + "-가까움", "NATIONWIDE", "ALWAYS_OPEN", null, null), atDistance(0.5f));
        long housing = policy(tag + "-주거", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        category(housing, "HOUSING");
        embed(housing, atDistance(0.8f));

        aiSearch(token, "월세").andExpect(jsonPath("$.lowRelevance").value(false))
                .andExpect(jsonPath("$.items[0].title").value(tag + "-가까움"));
        aiSearch(token, "월세", "category", "HOUSING").andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalCount").value(0));
    }

    @Test
    void 기준값과_정확히_같은_거리는_넘지_않은_것으로_본다() throws Exception {
        consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        long id = policy(tag + "-경계", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        embed(id, atDistance(0.7f));
        double distance = jdbc.queryForObject(
                "SELECT embedding <=> CAST(? AS vector) FROM policy_embeddings WHERE policy_id = ?", Double.class,
                literal(near(0)), id);
        AiSearchService service = new AiSearchService(embeddingModel, policyQueryMapper, regionService,
                aiConsentService, rateLimiter,
                new AiSearchProperties(true, "text-embedding-3-small", 100, 100, 30, 3000, Duration.ofSeconds(5),
                        distance, distance));

        AiSearchResponse atBoundary = service.search(userId, "월세", null, null, null, false, false);
        assertThat(atBoundary.items().getFirst().title()).isEqualTo(tag + "-경계");
        assertThat(atBoundary.lowRelevance()).isFalse();
    }

    @Test
    void 두_기준의_관계가_맞지_않으면_설정을_거부한다() {
        assertThatThrownBy(() -> new AiSearchProperties(true, "m", 1, 1, 1, 1, Duration.ofSeconds(1), 0.8, 0.7))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void AI_검색은_로그인과_AI_전송_동의가_필요하고_검색어는_1자에서_100자다() throws Exception {
        mvc.perform(get("/api/policies/ai-search").param("q", "월세")).andExpect(status().isUnauthorized());

        userId = userRepository.saveAndFlush(User.create()).getId();
        String token = tokenService.issue(userId).accessToken();
        aiSearch(token, "월세").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AI_CONSENT_REQUIRED"));
        assertThat(rateLimiter.count(userLimitKey())).isZero();

        aiConsentService.agree(userId);
        mvc.perform(get("/api/policies/ai-search").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
        aiSearch(token, "   ").andExpect(status().isBadRequest());
        aiSearch(token, "가".repeat(101)).andExpect(status().isBadRequest());
        verify(embeddingModel, never()).call(any());
    }

    @Test
    void AI_검색_한도를_넘으면_429이고_AI를_부르지_않는다() throws Exception {
        String token = consentedUser();
        redis.opsForValue().set("rate:" + userLimitKey(), "30", Duration.ofHours(1));

        aiSearch(token, "월세").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AI_SEARCH_USER_LIMIT"))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        verify(embeddingModel, never()).call(any());
        assertThat(rateLimiter.count(userLimitKey())).isEqualTo(30);

        // 전체 한도를 넘으면 먼저 잡은 사용자 횟수를 돌려준다
        redis.delete("rate:" + userLimitKey());
        String serviceKey = "ai-search-all:" + TODAY.format(DateTimeFormatter.BASIC_ISO_DATE);
        redis.opsForValue().set("rate:" + serviceKey, "3000", Duration.ofHours(1));
        aiSearch(token, "월세").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AI_SEARCH_SERVICE_LIMIT"));
        verify(embeddingModel, never()).call(any());
        assertThat(rateLimiter.count(userLimitKey())).isZero();
        assertThat(rateLimiter.count(serviceKey)).isEqualTo(3000);
    }

    @Test
    void AI가_실패하면_503이고_횟수를_돌려주며_제한_시간을_넘으면_503이고_횟수를_돌려주지_않는다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenThrow(new IllegalStateException("https://api.openai.com sk-test"));
        aiSearch(token, "월세").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_SEARCH_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("openai"))));
        assertThat(rateLimiter.count(userLimitKey())).isZero();

        doAnswer(invocation -> {
            Thread.sleep(2000);
            return response(near(0));
        }).when(embeddingModel).call(any());
        long started = System.nanoTime();
        aiSearch(token, "월세").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_SEARCH_UNAVAILABLE"));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMillis(1500));
        assertThat(rateLimiter.count(userLimitKey())).isEqualTo(1);
    }

    @Test
    void AI_검색이_꺼져_있으면_AI를_부르지_않고_사용할_수_없다고_알린다() {
        AiSearchService disabled = new AiSearchService(embeddingModel, policyQueryMapper, regionService,
                aiConsentService, rateLimiter,
                new AiSearchProperties(false, "text-embedding-3-small", 100, 100, 30, 3000, Duration.ofSeconds(5), 0.65, 0.75));

        assertThatThrownBy(() -> disabled.search(1L, "월세", null, null, null, false, false))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AI_SEARCH_UNAVAILABLE);
        verify(embeddingModel, never()).call(any());
    }

    @Test
    void AI_검색은_기본으로_마감_정책을_빼고_기간_미정은_남기며_includeClosed로_마감도_보여준다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(policy(tag + "-종료", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(10), TODAY.minusDays(5)), near(0));
        embed(policy(tag + "-진행", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(1), TODAY.plusDays(5)), near(1));
        embed(policy(tag + "-예정", "NATIONWIDE", "FIXED_PERIOD", TODAY.plusDays(3), TODAY.plusDays(9)), near(2));
        embed(policy(tag + "-미정", "NATIONWIDE", "TO_BE_ANNOUNCED", null, null), near(3));

        // 마감은 AI 결과에도 제목 일치 섹션에도 없다
        String body = aiSearch(token, tag).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title"))
                .contains(tag + "-진행", tag + "-예정", tag + "-미정").doesNotContain(tag + "-종료");
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].applicationStatus")).doesNotContain("CLOSED");
        assertThat(JsonPath.<List<String>>read(body, "$.keywordMatches[*].title")).doesNotContain(tag + "-종료");

        body = aiSearch(token, tag, "includeClosed", "true").andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title")).contains(tag + "-종료", tag + "-진행");
        // 직접 고른 상태는 includeClosed와 상관없이 그대로 따른다
        aiSearch(token, tag, "status", "CLOSED").andExpect(jsonPath("$.items[*].applicationStatus")
                .value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("CLOSED"))));
        aiSearch(token, tag, "status", "TO_BE_ANNOUNCED").andExpect(jsonPath("$.items[*].applicationStatus")
                .value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("TO_BE_ANNOUNCED"))));
        aiSearch(token, tag, "includeClosed", "maybe").andExpect(status().isBadRequest());
    }

    @Test
    void AI_검색_결과의_내_판정은_단건_판정과_같고_순위는_그대로이며_조회는_고정_횟수다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        long young = policy(tag + "-청년", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        ageRule(young, 19, 34);
        long tooYoung = policy(tag + "-미성년", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        ageRule(tooYoung, 10, 15);
        long plain = policy(tag + "-조건없음", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        long viaTitle = policy(tag + "-제목만", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        ageRule(viaTitle, 19, 34);
        long open = policy(tag + "-누구나", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        group(latestVersionId(open), null, "AND", 0);
        embed(young, near(0));
        embed(tooYoung, near(1));
        embed(plain, near(2));
        embed(open, near(3));

        // 프로필이 없으면 배지 없이 순서만 돌려준다
        String before = aiSearch(token, tag).andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibilityAvailable").value(false))
                .andExpect(jsonPath("$.items[0].myResult").doesNotExist())
                .andExpect(jsonPath("$.keywordMatches[0].myResult").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        saveProfile();
        org.mockito.Mockito.clearInvocations(eligibilityMapper);
        String after = aiSearch(token, tag).andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibilityAvailable").value(true))
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<Integer>>read(after, "$.items[*].id")).isEqualTo(JsonPath.read(before, "$.items[*].id"));
        assertThat(JsonPath.<List<Integer>>read(after, "$.keywordMatches[*].id"))
                .isEqualTo(JsonPath.read(before, "$.keywordMatches[*].id"));
        assertThat(JsonPath.<List<Integer>>read(after, "$.keywordMatches[*].id")).contains((int) viaTitle);
        // 결과 8건이어도 배지용 조회는 정책 수와 상관없이 한 번씩이다
        verify(eligibilityMapper, org.mockito.Mockito.times(1)).findApplicant(userId);
        verify(eligibilityMapper, org.mockito.Mockito.times(1)).findCurrentVersionsByPolicyIds(any(), any());
        verify(eligibilityMapper, org.mockito.Mockito.times(1)).findTargets(any(), any());
        verify(eligibilityMapper, org.mockito.Mockito.times(1)).findGroups(any());
        verify(eligibilityMapper, org.mockito.Mockito.times(1)).findConditions(any());
        verify(eligibilityMapper, org.mockito.Mockito.times(1)).findValues(any());

        List<Integer> ids = new java.util.ArrayList<>(JsonPath.<List<Integer>>read(after, "$.items[*].id"));
        ids.addAll(JsonPath.<List<Integer>>read(after, "$.keywordMatches[*].id"));
        assertThat(ids).contains((int) young, (int) tooYoung, (int) plain, (int) viaTitle);
        for (int id : ids) {
            List<String> mine = JsonPath.read(after, "$..[?(@.id == %d)].myResult".formatted(id));
            String single = JsonPath.read(mvc.perform(get("/api/policies/{id}/eligibility", id)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse().getContentAsString(), "$.result");
            assertThat(mine).containsExactly(single);
        }
        assertThat(JsonPath.<List<String>>read(after, "$.items[?(@.id == %d)].myResult".formatted(tooYoung)))
                .containsExactly("INELIGIBLE");
        assertThat(JsonPath.<List<String>>read(after, "$.items[?(@.id == %d)].myResult".formatted(young)))
                .containsExactly("ELIGIBLE");
        // 조건이 없는 정책만 '누구나 참여'로 구분한다
        assertThat(JsonPath.<List<Boolean>>read(after, "$.items[?(@.id == %d)].openToAll".formatted(open)))
                .containsExactly(true);
        assertThat(JsonPath.<List<Boolean>>read(after, "$.items[?(@.id == %d)].openToAll".formatted(young)))
                .containsExactly(false);
    }

    @Test
    void 내_판정_계산이_실패해도_AI_검색_결과는_돌려주고_프로필_없음으로_알리지_않는다(CapturedOutput output) throws Exception {
        String token = consentedUser();
        saveProfile();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(policy(tag + "-청년", "NATIONWIDE", "ALWAYS_OPEN", null, null), near(0));
        org.mockito.Mockito.doThrow(new IllegalStateException("비밀내용"))
                .when(eligibilityMapper).findCurrentVersionsByPolicyIds(any(), any());

        aiSearch(token, "비밀검색어").andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value(tag + "-청년"))
                .andExpect(jsonPath("$.items[0].myResult").doesNotExist())
                .andExpect(jsonPath("$.eligibilityAvailable").value(true));
        assertThat(output).contains("AI 검색 내 판정 실패: IllegalStateException").doesNotContain("비밀검색어", "비밀내용");
    }

    @Test
    void AI_검색_결과가_없어도_프로필이_있으면_eligibilityAvailable은_true다() throws Exception {
        String token = consentedUser();
        saveProfile();
        float[] opposite = new float[1536];
        opposite[0] = -1;
        when(embeddingModel.call(any())).thenReturn(response(opposite));

        aiSearch(token, tag).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.keywordMatches").isEmpty())
                .andExpect(jsonPath("$.eligibilityAvailable").value(true));
    }

    @Test
    void AI_검색은_검색어의_지역으로_AI_결과와_이름_검색을_거르고_전국_정책은_남긴다(CapturedOutput output) throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        String q = "서울 " + tag;
        embed(policy(q + "-전국", "NATIONWIDE", "ALWAYS_OPEN", null, null), near(0));
        long seoul = policy(q + "-서울대상", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(seoul, "1100000000");
        embed(seoul, near(1));
        long busan = policy(q + "-부산대상", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(busan, "2600000000");
        embed(busan, near(2));
        long seoulName = policy(q + "-서울이름", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(seoulName, "1121500000");
        long busanName = policy(q + "-부산이름", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(busanName, "2600000000");

        String body = aiSearch(token, q).andExpect(status().isOk())
                .andExpect(jsonPath("$.queryRegion").value("서울특별시"))
                .andExpect(jsonPath("$.items[0:2].title").value(contains(q + "-전국", q + "-서울대상")))
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(q + "-서울이름")))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title")).doesNotContain(q + "-부산대상");
        // 감지한 지역은 로그에 남기지 않는다
        assertThat(output).doesNotContain("서울특별시");

        // 화면에서 고른 지역이 우선한다
        body = aiSearch(token, q, "regionCode", "2600000000").andExpect(status().isOk())
                .andExpect(jsonPath("$.queryRegion").doesNotExist())
                .andExpect(jsonPath("$.items[0:2].title").value(contains(q + "-전국", q + "-부산대상")))
                .andExpect(jsonPath("$.keywordMatches[*].title").value(contains(q + "-부산이름")))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title")).doesNotContain(q + "-서울대상");

        aiSearch(token, q, "ignoreQueryRegion", "true").andExpect(status().isOk())
                .andExpect(jsonPath("$.queryRegion").doesNotExist())
                .andExpect(jsonPath("$.items[0:3].title").value(contains(
                        q + "-전국", q + "-서울대상", q + "-부산대상")))
                .andExpect(jsonPath("$.keywordMatches[*].title").value(containsInAnyOrder(
                        q + "-서울이름", q + "-부산이름")));
        aiSearch(token, q, "ignoreQueryRegion", "maybe").andExpect(status().isBadRequest());

        // 지역 단어를 지우지 않고 요청당 한 번만 임베딩한다
        ArgumentCaptor<EmbeddingRequest> request = ArgumentCaptor.forClass(EmbeddingRequest.class);
        verify(embeddingModel, org.mockito.Mockito.times(3)).call(request.capture());
        assertThat(request.getAllValues()).allSatisfy(r -> assertThat(r.getInstructions()).containsExactly(q));
    }

    @Test
    void AI_검색의_줄임말은_원래_말과_정식_이름으로_이름_검색하고_AI_결과와_임베딩_입력은_그대로다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        embed(policy(tag + "-임베딩", "NATIONWIDE", "ALWAYS_OPEN", null, null), near(0));
        // 실제 정책보다 앞에 오도록 오늘 마감하는 모집 중 정책으로 둔다
        policy("국민취업지원 " + tag, "NATIONWIDE", "FIXED_PERIOD", TODAY, TODAY);
        policy("아르바이트 " + tag, "NATIONWIDE", "FIXED_PERIOD", TODAY, TODAY);
        policy("국취제 " + tag, "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy("알바 " + tag, "NATIONWIDE", "ALWAYS_OPEN", null, null);
        // 두 말이 다 든 제목은 한 번만 나온다
        policy("알바 " + tag + " 아르바이트", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy("알바 " + tag + " 마감", "NATIONWIDE", "FIXED_PERIOD", TODAY.minusDays(10), TODAY.minusDays(5));
        long busan = policy("알바 " + tag + " 부산", "INCLUDED_REGIONS", "ALWAYS_OPEN", null, null);
        target(busan, "2600000000");

        String plain = aiSearch(token, tag, "regionCode", "1100000000").andExpect(jsonPath("$.nameKeyword").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        for (String[] pair : new String[][] {{"국취제", "국민취업지원"}, {"알바", "아르바이트"}}) {
            String body = aiSearch(token, pair[0] + " " + tag, "regionCode", "1100000000").andExpect(status().isOk())
                    .andExpect(jsonPath("$.nameKeyword").value(pair[1]))
                    .andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<List<Integer>>read(body, "$.items[*].id"))
                    .isEqualTo(JsonPath.read(plain, "$.items[*].id"));
            List<String> titles = JsonPath.read(body, "$.keywordMatches[*].title");
            // 실제 정책에는 제목이 같은 것이 있어 중복은 id로 본다
            assertThat(JsonPath.<List<Integer>>read(body, "$.keywordMatches[*].id")).doesNotHaveDuplicates();
            assertThat(titles).hasSizeLessThanOrEqualTo(5)
                    .contains(pair[0] + " " + tag)
                    .anyMatch(title -> title.contains(pair[1]))
                    .noneMatch(title -> title.endsWith("마감") || title.endsWith("부산"));
        }
        ArgumentCaptor<EmbeddingRequest> request = ArgumentCaptor.forClass(EmbeddingRequest.class);
        verify(embeddingModel, org.mockito.Mockito.times(3)).call(request.capture());
        assertThat(request.getAllValues()).extracting(r -> r.getInstructions().getFirst())
                .containsExactly(tag, "국취제 " + tag, "알바 " + tag);
    }

    private void saveProfile() {
        profileService.save(userId, new ProfileRequest(LocalDate.of(2000, 1, 1), "4111000000",
                EmploymentStatus.JOB_SEEKING, null, null, null, null, null, null, null, null));
    }

    private void ageRule(long policyId, int min, int max) {
        long root = group(latestVersionId(policyId), null, "AND", 0);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, value_number,
                    value_number_upper, reference_date_rule, sort_order)
                VALUES (?, 'AGE', 'BETWEEN', ?, ?, 'EVALUATION_DATE', 0)""", root, min, max);
    }

    private String consentedUser() {
        userId = userRepository.saveAndFlush(User.create()).getId();
        aiConsentService.agree(userId);
        return tokenService.issue(userId).accessToken();
    }

    private String userLimitKey() {
        return "ai-search-user:" + userId + ":" + TODAY.format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    private ResultActions aiSearch(String token, String q, String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/policies/ai-search").param("q", q)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request);
    }

    // 실제 정책 벡터와 겹치지 않게 첫 축 근처에 둔다. step이 클수록 첫 축에서 멀어진다
    private static float[] near(int step) {
        float[] vector = new float[1536];
        vector[0] = 1;
        vector[1] = step * 0.01f;
        return vector;
    }

    // near(0) 검색어와의 코사인 거리가 distance인 단위 벡터
    private static float[] atDistance(float distance) {
        float[] vector = new float[1536];
        vector[0] = 1 - distance;
        vector[1] = (float) Math.sqrt(1 - (double) vector[0] * vector[0]);
        return vector;
    }

    private static EmbeddingResponse response(float[] vector) {
        return new EmbeddingResponse(List.of(new Embedding(vector, 0)));
    }

    private void embed(long policyId, float[] vector) {
        embed(policyId, vector, "text-embedding-3-small");
    }

    private void embed(long policyId, float[] vector, String model) {
        jdbc.update("""
                INSERT INTO policy_embeddings (policy_id, text_hash, model, embedding)
                VALUES (?, repeat('0', 64), ?, CAST(? AS vector))""", policyId, model, literal(vector));
    }

    private static String literal(float[] vector) {
        StringBuilder literal = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            literal.append(i == 0 ? "" : ",").append(vector[i]);
        }
        return literal.append(']').toString();
    }

    private long group(long versionId, Long parentId, String operator, int sortOrder) {
        return jdbc.queryForObject("""
                INSERT INTO eligibility_rule_groups (policy_version_id, parent_group_id, logical_operator, sort_order)
                VALUES (?, ?, ?, ?) RETURNING id""", Long.class, versionId, parentId, operator, sortOrder);
    }

    @Test
    void 키워드_검색은_와일드카드를_문자_그대로_찾는다() throws Exception {
        policy(tag + " 100퍼센트", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy(tag + " 50%할인", "NATIONWIDE", "ALWAYS_OPEN", null, null);
        policy(tag + " 가_나\\다", "NATIONWIDE", "ALWAYS_OPEN", null, null);

        for (String[] expected : new String[][] {{"0%", " 50%할인"}, {"_", " 가_나\\다"}, {"나\\", " 가_나\\다"}, {"\\다", " 가_나\\다"}}) {
            mvc.perform(get("/api/policies").param("keyword", tag + " " + expected[0])).andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[*].title").value(contains(tag + expected[1])));
        }
    }

    // 실제 커밋된 사용자와 여러 스레드가 필요해 테스트 트랜잭션 없이 실행한다
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 연결_풀보다_많은_AI_검색이_겹쳐도_서로_연결을_기다리며_멈추지_않는다() throws Exception {
        String token = consentedUser();
        when(embeddingModel.call(any())).thenReturn(response(near(0)));
        ExecutorService pool = Executors.newFixedThreadPool(20);
        try {
            List<Future<Integer>> results = pool.invokeAll(Collections.nCopies(20,
                    () -> aiSearch(token, "월세").andReturn().getResponse().getStatus()));
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdown();
            userRepository.deleteById(userId);
        }
    }
}
