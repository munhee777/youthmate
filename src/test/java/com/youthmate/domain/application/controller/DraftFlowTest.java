package com.youthmate.domain.application.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.youthmate.domain.application.draft.DraftInput;
import com.youthmate.domain.application.draft.DraftWriter;
import com.youthmate.domain.application.draft.DraftWriter.CommonDraft;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentExtra;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.AiConsentService;
import com.youthmate.domain.user.service.ProfileService;
import com.youthmate.domain.user.service.TokenService;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.support.RedisTestCleaner;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class DraftFlowTest {

    private static final String GWANGJIN = "1121500000";

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired UserRepository userRepository;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    @Autowired ProfileService profileService;
    @Autowired AiConsentService aiConsentService;
    // 실제 OpenAI를 부르지 않는다
    @MockitoBean DraftWriter writer;
    MockMvc mvc;

    private Long userId;
    private String token;
    private long applicationId;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        RedisTestCleaner.clearRateLimits(redis);
        userId = userRepository.saveAndFlush(User.create()).getId();
        token = tokenService.issue(userId).accessToken();
        aiConsentService.agree(userId);
        when(writer.model()).thenReturn("test-model");
        when(writer.writeCommon(any())).thenReturn(new CommonDraft("동기 초안", "소개 초안", "계획 초안"));
        when(writer.writeCustom(any(), any(), any())).thenReturn("문항 초안");
        applicationId = startApplication(policy("초안 정책"));
    }

    @AfterEach
    void tearDown() {
        refreshTokenStore.deleteAllOf(userId);
        RedisTestCleaner.clearRateLimits(redis);
    }

    @Test
    void 공통_초안을_만들면_세_문항이_생기고_다시_만들면_같은_문항을_덮어쓴다() throws Exception {
        saveProfile();
        drafts().andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.remainingToday").value(10));

        generateCommon().andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].questionType").value(contains("MOTIVATION", "INTRODUCTION", "PLAN")))
                .andExpect(jsonPath("$.items[0].answer").value("동기 초안"))
                .andExpect(jsonPath("$.items[0].aiDraft").value("동기 초안"))
                .andExpect(jsonPath("$.items[0].model").value("test-model"))
                .andExpect(jsonPath("$.remainingToday").value(9));

        when(writer.writeCommon(any())).thenReturn(new CommonDraft("새 동기", "새 소개", "새 계획"));
        generateCommon().andExpect(jsonPath("$.items", hasSize(3))).andExpect(jsonPath("$.items[2].answer").value("새 계획"));
    }

    @Test
    void AI에는_만_나이와_소득_구간과_메모만_보내고_생년월일과_정확한_소득은_보내지_않는다() throws Exception {
        saveProfile();
        mvc.perform(auth(put("/api/users/me/applications/{id}/drafts/note", applicationId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"카페 아르바이트 2년\"}"))
                .andExpect(status().isNoContent());

        drafts().andExpect(jsonPath("$.note").value("카페 아르바이트 2년"))
                .andExpect(jsonPath("$.aiInput[*].label").value(hasItem("만 나이")))
                // 성별은 AI로 보내지 않는다
                .andExpect(jsonPath("$.aiInput[*].label").value(org.hamcrest.Matchers.not(hasItem("성별"))))
                .andExpect(jsonPath("$.aiInput[*].value").value(hasItem("2,000만~3,000만 원 (2025년 기준)")));
        generateCommon().andExpect(status().isOk());

        ArgumentCaptor<DraftInput> input = ArgumentCaptor.forClass(DraftInput.class);
        verify(writer).writeCommon(input.capture());
        assertThat(input.getValue().note()).isEqualTo("카페 아르바이트 2년");
        assertThat(input.getValue().policy().title()).isEqualTo("초안 정책");
        assertThat(input.getValue().applicant().toString())
                .contains("서울특별시 광진구", "대학 졸업", "미혼")
                .doesNotContain("2000-01-01", "28000000", "SOLDIER", "군 복무");
    }

    @Test
    void 붙여넣은_문항은_글자_수_제한과_함께_따로_만들고_고치고_지울_수_있다() throws Exception {
        saveProfile();
        long draftId = addCustom("{\"question\":\"지원 동기를 쓰시오\",\"charLimit\":300}");

        mvc.perform(auth(post("/api/users/me/applications/{id}/drafts/{d}/generate", applicationId, draftId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value("문항 초안"));
        verify(writer).writeCustom(any(), eq("지원 동기를 쓰시오"), eq(300));

        mvc.perform(auth(put("/api/users/me/applications/{id}/drafts/{d}", applicationId, draftId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"고친 글\"}"))
                .andExpect(jsonPath("$.answer").value("고친 글")).andExpect(jsonPath("$.aiDraft").value("문항 초안"));

        mvc.perform(auth(delete("/api/users/me/applications/{id}/drafts/{d}", applicationId, draftId)))
                .andExpect(status().isNoContent());
        drafts().andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void 공통_문항은_지울_수_없고_붙여넣은_문항은_10개까지다() throws Exception {
        saveProfile();
        generateCommon();
        long common = ((Number) JsonPath.read(
                drafts().andReturn().getResponse().getContentAsString(), "$.items[0].id")).longValue();
        mvc.perform(auth(delete("/api/users/me/applications/{id}/drafts/{d}", applicationId, common)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DRAFT_NOT_CUSTOM"));

        for (int i = 0; i < 10; i++) {
            addCustom("{\"question\":\"문항 " + i + "\"}");
        }
        mvc.perform(auth(post("/api/users/me/applications/{id}/drafts/custom", applicationId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"11번째\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DRAFT_QUESTION_LIMIT"));
    }

    @Test
    void 하루_10회를_넘으면_429이고_실패한_생성은_세지_않는다() throws Exception {
        saveProfile();
        when(writer.writeCommon(any())).thenThrow(new BusinessException(ErrorCode.AI_UNAVAILABLE));
        generateCommon().andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
        drafts().andExpect(jsonPath("$.remainingToday").value(10));

        // 예외를 던지도록 설정된 메서드라 when(...)으로 다시 설정하면 그 자리에서 호출된다
        doReturn(new CommonDraft("a", "b", "c")).when(writer).writeCommon(any());
        for (int i = 0; i < 10; i++) {
            generateCommon().andExpect(status().isOk());
        }
        generateCommon().andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("DRAFT_USER_LIMIT"))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        verify(writer, times(11)).writeCommon(any());
    }

    @Test
    void 이미_생성_중이면_409이고_AI를_부르지_않으며_끝나면_잠금이_풀린다() throws Exception {
        saveProfile();
        redis.opsForValue().set("rate:draft-busy:" + userId, "1");

        generateCommon().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DRAFT_IN_PROGRESS"));
        verify(writer, times(0)).writeCommon(any());
        drafts().andExpect(jsonPath("$.remainingToday").value(10));

        redis.delete("rate:draft-busy:" + userId);
        generateCommon().andExpect(status().isOk());
        generateCommon().andExpect(status().isOk());
        verify(writer, times(2)).writeCommon(any());
    }

    @Test
    void 프로필이_없으면_생성은_404이고_끝난_신청은_바꿀_수_없고_남의_신청은_404() throws Exception {
        drafts().andExpect(jsonPath("$.profileMissing").value(true)).andExpect(jsonPath("$.aiInput", hasSize(0)));
        generateCommon().andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROFILE_NOT_FOUND"));

        saveProfile();
        mvc.perform(auth(patch("/api/users/me/applications/{id}/status", applicationId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"WITHDRAWN\"}")).andExpect(status().isOk());
        drafts().andExpect(jsonPath("$.editable").value(false));
        generateCommon().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("APPLICATION_FINISHED"));

        long other = userRepository.saveAndFlush(User.create()).getId();
        mvc.perform(get("/api/users/me/applications/{id}/drafts", applicationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(other).accessToken()))
                .andExpect(status().isNotFound());
        refreshTokenStore.deleteAllOf(other);
        verify(writer, times(0)).writeCommon(any());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM application_drafts WHERE application_id = ?",
                Long.class, applicationId)).isZero();
    }

    @Test
    void AI_전송에_동의하지_않았거나_철회하면_생성은_403이고_AI를_부르지_않는다() throws Exception {
        saveProfile();
        aiConsentService.withdraw(userId);
        drafts().andExpect(jsonPath("$.aiConsent").value(false));
        generateCommon().andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("AI_CONSENT_REQUIRED"));
        long draftId = addCustom("{\"question\":\"지원 동기\",\"charLimit\":300}");
        mvc.perform(auth(post("/api/users/me/applications/{id}/drafts/{d}/generate", applicationId, draftId)))
                .andExpect(status().isForbidden());
        verify(writer, times(0)).writeCommon(any());
        verify(writer, times(0)).writeCustom(any(), any(), any());

        mvc.perform(auth(put("/api/users/me/consents/ai-transfer"))).andExpect(status().isNoContent());
        drafts().andExpect(jsonPath("$.aiConsent").value(true));
        generateCommon().andExpect(status().isOk());
        mvc.perform(auth(delete("/api/users/me/consents/ai-transfer"))).andExpect(status().isNoContent());
        drafts().andExpect(jsonPath("$.aiConsent").value(false));
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM user_consents WHERE user_id = ? AND consent_type = 'AI_TRANSFER'", Long.class, userId))
                .isEqualTo(1);
    }

    private ResultActions drafts() throws Exception {
        return mvc.perform(auth(get("/api/users/me/applications/{id}/drafts", applicationId))).andExpect(status().isOk());
    }

    private ResultActions generateCommon() throws Exception {
        return mvc.perform(auth(post("/api/users/me/applications/{id}/drafts/common", applicationId)));
    }

    private long addCustom(String json) throws Exception {
        String body = mvc.perform(auth(post("/api/users/me/applications/{id}/drafts/custom", applicationId))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void saveProfile() {
        profileService.save(userId, new ProfileRequest(LocalDate.of(2000, 1, 1), GWANGJIN, EmploymentStatus.JOB_SEEKING,
                new ProfileRequest.Income(ProfileInputStatus.PROVIDED, 28_000_000L, 2025), null, null,
                new ProfileRequest.Education(ProfileInputStatus.PROVIDED, EducationLevel.UNIVERSITY_GRADUATE),
                new ProfileRequest.MarriageAnswer(ProfileInputStatus.PROVIDED, Marriage.SINGLE),
                new ProfileRequest.GenderAnswer(ProfileInputStatus.PROVIDED, Gender.FEMALE),
                new ProfileRequest.EmploymentExtras(ProfileInputStatus.PROVIDED, java.util.Set.of(EmploymentExtra.FOUNDER)),
                new ProfileRequest.SpecialTargets(ProfileInputStatus.PROVIDED, java.util.Set.of(SpecialTarget.SOLDIER))));
    }

    private long startApplication(long policyId) throws Exception {
        String body = mvc.perform(auth(post("/api/users/me/applications"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"policyId\":" + policyId + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.application.id")).longValue();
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

    @Test
    void 문항의_널_문자는_500이_아니라_400이다() throws Exception {
        mvc.perform(auth(post("/api/users/me/applications/{id}/drafts/custom", applicationId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"a\\u0000b\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}
