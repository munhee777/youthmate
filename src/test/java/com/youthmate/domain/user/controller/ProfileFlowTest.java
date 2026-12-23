package com.youthmate.domain.user.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.domain.user.service.TokenService;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class ProfileFlowTest {

    private static final String GWANGJIN = "1121500000";
    private static final String SEOUL = "1100000000";

    @Autowired WebApplicationContext context;
    @Autowired UserRepository userRepository;
    @Autowired TokenService tokenService;
    @Autowired RefreshTokenStore refreshTokenStore;
    MockMvc mvc;

    private Long userId;
    private String accessToken;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        userId = userRepository.saveAndFlush(User.create()).getId();
        accessToken = tokenService.issue(userId).accessToken();
    }

    @AfterEach
    void tearDown() {
        refreshTokenStore.deleteAllOf(userId);
    }

    @Test
    void 지역_목록은_로그인_없이_조회된다() throws Exception {
        mvc.perform(get("/api/regions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(16))
                .andExpect(jsonPath("$[*].name", hasItem("서울특별시")));
        mvc.perform(get("/api/regions/{code}/children", SEOUL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("광진구")));
        mvc.perform(get("/api/regions/{code}/children", GWANGJIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REGION_NOT_FOUND"));
    }

    @Test
    void 프로필을_저장하면_지역_이름과_함께_조회되고_온보딩_완료가_된다() throws Exception {
        mvc.perform(auth(get("/api/users/me/profile")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROFILE_NOT_FOUND"));
        mvc.perform(auth(get("/api/users/me"))).andExpect(jsonPath("$.profileCompleted").value(false));

        save(body("2000-01-01", GWANGJIN, """
                "personalIncome": {"status": "PROVIDED", "annualGrossIncome": 30000000, "referenceYear": 2025}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.residenceRegion.sidoName").value("서울특별시"))
                .andExpect(jsonPath("$.residenceRegion.sigunguName").value("광진구"))
                .andExpect(jsonPath("$.personalIncome.annualGrossIncome").value(30000000))
                .andExpect(jsonPath("$.householdIncome.status").value("NOT_ANSWERED"))
                .andExpect(jsonPath("$.profileRevision").value(1));

        mvc.perform(auth(get("/api/users/me"))).andExpect(jsonPath("$.profileCompleted").value(true));
        mvc.perform(auth(get("/api/users/me/profile")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.residenceRegion.code").value(GWANGJIN));
    }

    @Test
    void 같은_값을_다시_저장하면_revision이_그대로이고_바뀌면_올라간다() throws Exception {
        String original = body("2000-01-01", GWANGJIN, "");
        save(original).andExpect(jsonPath("$.profileRevision").value(1));
        save(original).andExpect(jsonPath("$.profileRevision").value(1));

        save(body("2000-01-01", GWANGJIN, """
                "householdSize": {"status": "UNKNOWN"}"""))
                .andExpect(jsonPath("$.profileRevision").value(2));
    }

    @Test
    void 시도_코드나_없는_코드로는_저장할_수_없다() throws Exception {
        save(body("2000-01-01", SEOUL, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REGION"));
        save(body("2000-01-01", "9999999999", ""))
                .andExpect(jsonPath("$.code").value("INVALID_REGION"));
    }

    @Test
    void 만_14세_미만은_저장할_수_없다() throws Exception {
        String under14 = LocalDate.now(ZoneId.of("Asia/Seoul")).minusYears(14).plusDays(1).toString();
        String just14 = LocalDate.now(ZoneId.of("Asia/Seoul")).minusYears(14).toString();

        save(body(under14, GWANGJIN, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNDER_AGE"));
        save(body(just14, GWANGJIN, "")).andExpect(status().isOk());
    }

    @Test
    void 응답_상태와_값이_맞지_않으면_거부한다() throws Exception {
        save(body("2000-01-01", GWANGJIN, """
                "personalIncome": {"status": "PROVIDED"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
        save(body("2000-01-01", GWANGJIN, """
                "householdSize": {"status": "DECLINED", "size": 3}"""))
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
    }

    @Test
    void 학력과_혼인은_선택_입력이고_값이_바뀌면_revision이_올라간다() throws Exception {
        save(body("2000-01-01", GWANGJIN, ""))
                .andExpect(jsonPath("$.education.status").value("NOT_ANSWERED"))
                .andExpect(jsonPath("$.marriage.status").value("NOT_ANSWERED"));

        save(body("2000-01-01", GWANGJIN, """
                "education": {"status": "PROVIDED", "level": "UNIVERSITY_ENROLLED"},
                "marriage": {"status": "PROVIDED", "value": "SINGLE"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.education.level").value("UNIVERSITY_ENROLLED"))
                .andExpect(jsonPath("$.marriage.value").value("SINGLE"))
                .andExpect(jsonPath("$.profileRevision").value(2));

        save(body("2000-01-01", GWANGJIN, """
                "education": {"status": "PROVIDED"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
        save(body("2000-01-01", GWANGJIN, """
                "marriage": {"status": "DECLINED", "value": "MARRIED"}"""))
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
    }

    @Test
    void 성별은_선택_입력이고_값은_입력함일_때만_둘_수_있다() throws Exception {
        save(body("2000-01-01", GWANGJIN, ""))
                .andExpect(jsonPath("$.gender.status").value("NOT_ANSWERED"));

        save(body("2000-01-01", GWANGJIN, """
                "gender": {"status": "PROVIDED", "value": "FEMALE"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gender.value").value("FEMALE"))
                .andExpect(jsonPath("$.profileRevision").value(2));
        save(body("2000-01-01", GWANGJIN, """
                "gender": {"status": "DECLINED"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gender.status").value("DECLINED"))
                .andExpect(jsonPath("$.gender.value").doesNotExist());

        save(body("2000-01-01", GWANGJIN, """
                "gender": {"status": "PROVIDED"}"""))
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
        save(body("2000-01-01", GWANGJIN, """
                "gender": {"status": "DECLINED", "value": "MALE"}"""))
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
    }

    @Test
    void 취업_추가_항목은_선택_입력이고_해당_없음과_미응답을_구분한다() throws Exception {
        save(body("2000-01-01", GWANGJIN, ""))
                .andExpect(jsonPath("$.employmentExtras.status").value("NOT_ANSWERED"))
                .andExpect(jsonPath("$.employmentExtras.values").isEmpty());

        save(body("2000-01-01", GWANGJIN, """
                "employmentExtras": {"status": "PROVIDED", "values": ["FOUNDER", "FARMER"]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employmentExtras.status").value("PROVIDED"))
                .andExpect(jsonPath("$.employmentExtras.values").value(containsInAnyOrder("FOUNDER", "FARMER")))
                .andExpect(jsonPath("$.profileRevision").value(2));
        // 같은 내용을 다시 보내면 revision이 오르지 않는다
        save(body("2000-01-01", GWANGJIN, """
                "employmentExtras": {"status": "PROVIDED", "values": ["FARMER", "FOUNDER"]}"""))
                .andExpect(jsonPath("$.profileRevision").value(2));
        // 고른 항목이 없는 "입력함"은 해당 없음
        save(body("2000-01-01", GWANGJIN, """
                "employmentExtras": {"status": "PROVIDED", "values": []}"""))
                .andExpect(jsonPath("$.employmentExtras.status").value("PROVIDED"))
                .andExpect(jsonPath("$.employmentExtras.values").isEmpty())
                .andExpect(jsonPath("$.profileRevision").value(3));

        save(body("2000-01-01", GWANGJIN, """
                "employmentExtras": {"status": "DECLINED", "values": ["FOUNDER"]}"""))
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
    }

    @Test
    void 특화_대상_항목은_선택_입력이고_해당_없음과_미응답을_구분한다() throws Exception {
        save(body("2000-01-01", GWANGJIN, ""))
                .andExpect(jsonPath("$.specialTargets.status").value("NOT_ANSWERED"))
                .andExpect(jsonPath("$.specialTargets.values").isEmpty());

        save(body("2000-01-01", GWANGJIN, """
                "specialTargets": {"status": "PROVIDED", "values": ["SOLDIER", "SME_EMPLOYEE"]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialTargets.status").value("PROVIDED"))
                .andExpect(jsonPath("$.specialTargets.values").value(containsInAnyOrder("SME_EMPLOYEE", "SOLDIER")))
                .andExpect(jsonPath("$.profileRevision").value(2));
        save(body("2000-01-01", GWANGJIN, """
                "specialTargets": {"status": "PROVIDED", "values": []}"""))
                .andExpect(jsonPath("$.specialTargets.status").value("PROVIDED"))
                .andExpect(jsonPath("$.specialTargets.values").isEmpty())
                .andExpect(jsonPath("$.profileRevision").value(3));
        // PUT은 전체 교체라 생략하면 미응답으로 돌아간다
        save(body("2000-01-01", GWANGJIN, ""))
                .andExpect(jsonPath("$.specialTargets.status").value("NOT_ANSWERED"));

        save(body("2000-01-01", GWANGJIN, """
                "specialTargets": {"status": "DECLINED", "values": ["SOLDIER"]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_ANSWER"));
    }

    @Test
    void 로그인_없이_프로필을_저장할_수_없다() throws Exception {
        mvc.perform(put("/api/users/me/profile").contentType(MediaType.APPLICATION_JSON)
                        .content(body("2000-01-01", GWANGJIN, "")))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions save(String json) throws Exception {
        return mvc.perform(auth(put("/api/users/me/profile")).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder auth(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    private static String body(String dateOfBirth, String regionCode, String extra) {
        return """
                {"dateOfBirth": "%s", "residenceRegionCode": "%s", "employmentStatus": "STUDENT"%s}
                """.formatted(dateOfBirth, regionCode, extra.isBlank() ? "" : ", " + extra);
    }

    @Test
    void 추가_항목에_null이_섞이면_400이다() throws Exception {
        for (String field : new String[] {"employmentExtras", "specialTargets"}) {
            save(body("2000-01-01", GWANGJIN, """
                    "%s": {"status": "PROVIDED", "values": [null]}""".formatted(field)))
                    .andExpect(status().isBadRequest());
        }
    }
}
