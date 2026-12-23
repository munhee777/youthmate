package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.collect.PolicySnapshot.RuleCondition;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleGroup;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleNode;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class YouthCenterPolicyMapperTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> REGIONS = regionCodesFromV2();

    private final YouthCenterPolicyMapper mapper = new YouthCenterPolicyMapper();

    @Test
    void 실제_응답_100건을_모두_변환하고_지역을_빠짐없이_맞춘다() throws IOException {
        JsonNode list = JSON.readTree(Path.of("src/test/resources/fixtures/youth-center-policies-100.json").toFile())
                .path("result").path("youthPolicyList");
        List<PolicySnapshot> snapshots = list.valueStream()
                .map(node -> mapper.map(JSON.treeToValue(node, YouthCenterPolicy.class), REGIONS, null,
                        LocalDate.of(2026, 11, 20)))
                .toList();

        assertThat(snapshots).hasSize(100);
        // 지역 미상은 지자체가 사실상 전국을 나열한 경우뿐(코드 매칭 실패 0)
        assertThat(snapshots).filteredOn(s -> s.content().regionScopeType() == RegionScopeType.UNSPECIFIED)
                .extracting(s -> s.content().title()).containsExactly("귀환 청년 주거지원(공공기관 사택제공)");
        assertThat(snapshots).filteredOn(s -> s.content().applicationPeriodType() == ApplicationPeriodType.FIXED_PERIOD)
                .hasSize(52)
                .allMatch(s -> s.content().applicationStartDate() != null);
        // 원본 오류("20260309 ~ 20250316", 종료가 시작보다 앞섬)는 기간을 믿지 않고 미정으로 둔다
        assertThat(snapshots).filteredOn(s -> s.content().applicationPeriodType() == ApplicationPeriodType.TO_BE_ANNOUNCED)
                .extracting(s -> s.content().title()).containsExactly("시군 청년예술인 협력공연");
        assertThat(snapshots).filteredOn(s -> s.content().applicationPeriodType() == ApplicationPeriodType.CLOSED)
                // 원본 마감 7건 + 상시 모집이지만 사업이 끝난 2건
                .hasSize(9).extracting(s -> s.content().title()).contains("대구청년주간 개최", "신복지 사각지대 발굴지원");
        assertThat(snapshots).allMatch(s -> s.sourceUrl().endsWith(s.externalId()) && s.sourceModifiedAt() != null);
    }

    @Test
    void 일반구는_상위_시로_맞추고_모든_시군구면_전국_모르는_코드가_있으면_지역_미상() {
        assertThat(map(Map.of("zipCd", "41111,41113,44790")).regionCodes())
                .containsExactly("4111000000", "4479000000");
        assertThat(map(Map.of("zipCd", "11215")).regionCodes()).containsExactly("1121500000");
        String all = REGIONS.stream().filter(c -> !c.endsWith("00000000")).map(c -> c.substring(0, 5)).collect(Collectors.joining(","));
        assertThat(map(Map.of("zipCd", all)).content().regionScopeType()).isEqualTo(RegionScopeType.NATIONWIDE);
        PolicySnapshot unknown = map(Map.of("zipCd", "44790,99999"));
        assertThat(unknown.content().regionScopeType()).isEqualTo(RegionScopeType.UNSPECIFIED);
        assertThat(unknown.regionCodes()).isEmpty();
    }

    @Test
    void 지자체가_시군구를_200개_이상_나열하면_지역_미상_중앙부처는_그대로() {
        String all = REGIONS.stream().filter(c -> !c.endsWith("00000000")).map(c -> c.substring(0, 5))
                .collect(Collectors.joining(","));
        assertThat(map(Map.of("zipCd", all, "pvsnInstGroupCd", "0054002")).content().regionScopeType())
                .isEqualTo(RegionScopeType.UNSPECIFIED);
        assertThat(map(Map.of("zipCd", all, "pvsnInstGroupCd", "0054001")).content().regionScopeType())
                .isEqualTo(RegionScopeType.NATIONWIDE);
        assertThat(map(Map.of("zipCd", "44790,44760", "pvsnInstGroupCd", "0054002")).content().regionScopeType())
                .isEqualTo(RegionScopeType.INCLUDED_REGIONS);
    }

    @Test
    void 시도_코드는_시도로_개편으로_없어진_인천_구는_새_구들로_넓힌다() {
        PolicySnapshot daejeon = map(Map.of("zipCd", "30000"));
        assertThat(daejeon.content().regionScopeType()).isEqualTo(RegionScopeType.INCLUDED_REGIONS);
        assertThat(daejeon.regionCodes()).containsExactly("3000000000");
        assertThat(map(Map.of("zipCd", "28110,28140,28260")).regionCodes())
                .containsExactly("2812500000", "2815500000", "2827500000", "2829000000");
        // 온통청년의 인천 전체 표기(새 구 중 제물포구·검단구만 있음)는 영종구·서해구까지 덮는다
        assertThat(map(Map.of("zipCd", "28125,28177,28185,28200,28237,28245,28290,28710,28720")).regionCodes())
                .contains("2815500000", "2827500000").hasSize(11);
    }

    @Test
    void 신청_기간_코드와_날짜를_변환한다() {
        PolicySnapshot fixed = map(Map.of("aplyPrdSeCd", "0057001", "aplyYmd", "20261118 ~ 20261215"));
        assertThat(fixed.content().applicationStartDate()).isEqualTo(LocalDate.of(2026, 11, 18));
        assertThat(fixed.content().applicationEndDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(map(Map.of("aplyPrdSeCd", "0057003")).content().applicationPeriodType())
                .isEqualTo(ApplicationPeriodType.CLOSED);
        assertThat(map(Map.of("aplyPrdSeCd", "0057001", "aplyYmd", "")).content().applicationPeriodType())
                .isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
    }

    @Test
    void 상시_모집이어도_사업_종료일이_지났으면_마감이고_날짜를_못_읽으면_상시로_둔다() {
        LocalDate today = LocalDate.of(2026, 12, 20);
        assertThat(alwaysOpenUntil("20261219", today)).isEqualTo(ApplicationPeriodType.CLOSED);
        assertThat(alwaysOpenUntil("20261220", today)).isEqualTo(ApplicationPeriodType.ALWAYS_OPEN);
        assertThat(alwaysOpenUntil("", today)).isEqualTo(ApplicationPeriodType.ALWAYS_OPEN);
        assertThat(alwaysOpenUntil("2026년", today)).isEqualTo(ApplicationPeriodType.ALWAYS_OPEN);
    }

    @Test
    void 상시_모집의_사업_종료일이_지난해_12월_31일이면_한_해_동안_기간_미정이다() {
        assertThat(alwaysOpenUntil("20261231", LocalDate.of(2026, 12, 31))).isEqualTo(ApplicationPeriodType.ALWAYS_OPEN);
        assertThat(alwaysOpenUntil("20261231", LocalDate.of(2027, 1, 1))).isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
        assertThat(alwaysOpenUntil("20261231", LocalDate.of(2027, 12, 31))).isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
        assertThat(alwaysOpenUntil("20261231", LocalDate.of(2028, 1, 1))).isEqualTo(ApplicationPeriodType.CLOSED);
        assertThat(alwaysOpenUntil("20261130", LocalDate.of(2027, 1, 1))).isEqualTo(ApplicationPeriodType.CLOSED);
    }

    private ApplicationPeriodType alwaysOpenUntil(String businessEnd, LocalDate today) {
        return mapper.map(JSON.convertValue(fields(Map.of("bizPrdEndYmd", businessEnd)), YouthCenterPolicy.class),
                REGIONS, null, today).content().applicationPeriodType();
    }

    @Test
    void 서산시_기관이_올린_정책의_태안군_코드는_서산시로_바로잡고_태안군_기관은_그대로_둔다() {
        assertThat(map(Map.of("zipCd", "44825", "sprvsnInstCd", "4530329")).regionCodes()).containsExactly("4421000000");
        assertThat(map(Map.of("zipCd", "44825", "sprvsnInstCd", "4620136")).regionCodes()).containsExactly("4482500000");
        assertThat(map(Map.of("zipCd", "44825")).regionCodes()).containsExactly("4482500000");
    }

    @Test
    void 신청자_나이로_볼_수_없는_값은_확인_필요로_두고_좁은_청년_나이는_그대로_쓴다() {
        assertThat(attribute(age("출생기본소득", "1", "18"))).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(attribute(age("영아수당", "0", "1"))).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(attribute(age("자립준비청년 자립수당", "18", "20"))).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(attribute(age("천원의 아침밥", "34", "99"))).isEqualTo(EligibilityAttribute.OTHER);

        assertThat(attribute(age("자립준비청년 자립수당", "18", "24"))).isEqualTo(EligibilityAttribute.AGE);
        assertThat(attribute(age("청년문화예술패스", "19", "20"))).isEqualTo(EligibilityAttribute.AGE);
        assertThat(attribute(age("직업계고 현장실습", "16", "18"))).isEqualTo(EligibilityAttribute.AGE);
        assertThat(attribute(age("청년창업", "1", "39"))).isEqualTo(EligibilityAttribute.AGE);
    }

    private RuleNode age(String title, String min, String max) {
        return only(map(Map.of("plcyNm", title, "sprtTrgtMinAge", min, "sprtTrgtMaxAge", max)));
    }

    @Test
    void 제한이_없으면_조건이_없는_AND_루트가_된다() {
        assertThat(map(Map.of()).rules()).isEqualTo(new RuleGroup(LogicalOperator.AND, List.of()));
        assertThat(map(Map.of("schoolCd", "0049001,0049002,0049003,0049004,0049005,0049006,0049007,0049008,0049009"))
                .rules().children()).isEmpty();
    }

    @Test
    void 나이는_기준일_여유_규칙으로_만들고_뒤집힌_범위는_확인_필요() {
        RuleCondition age = (RuleCondition) map(Map.of("sprtTrgtMinAge", "19", "sprtTrgtMaxAge", "39"))
                .rules().children().getFirst();
        assertThat(age.spec().attribute()).isEqualTo(EligibilityAttribute.AGE);
        assertThat(age.spec().operator()).isEqualTo(ComparisonOperator.BETWEEN);
        assertThat(age.spec().value()).isEqualTo(19L);
        assertThat(age.spec().valueUpper()).isEqualTo(39L);
        assertThat(age.spec().referenceDateRule()).isEqualTo(ReferenceDateRule.EVALUATION_DATE_WITH_MARGIN);

        RuleCondition maxOnly = (RuleCondition) map(Map.of("sprtTrgtMaxAge", "34")).rules().children().getFirst();
        assertThat(maxOnly.spec().operator()).isEqualTo(ComparisonOperator.LTE);
        assertThat(maxOnly.spec().value()).isEqualTo(34L);

        RuleCondition reversed = (RuleCondition) map(Map.of("sprtTrgtMinAge", "40", "sprtTrgtMaxAge", "19"))
                .rules().children().getFirst();
        assertThat(reversed.spec().attribute()).isEqualTo(EligibilityAttribute.OTHER);
    }

    @Test
    void 취업_코드는_옮길_수_있는_만큼_옮기고_기타는_확인_필요로_넓힌다() {
        RuleGroup employed = (RuleGroup) only(map(Map.of("jobCd", "0013001")));
        assertThat(employed.operator()).isEqualTo(LogicalOperator.OR);
        assertThat(codes(employed.children().get(0))).containsExactly("EMPLOYED");
        RuleGroup otherProfile = (RuleGroup) employed.children().get(1);
        assertThat(codes(otherProfile.children().get(0))).containsExactly("OTHER");
        assertThat(attribute(otherProfile.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);

        // 프리랜서·일용·단기근로·창업·영농은 대표 상태와 겹칠 수 있어 프로필의 추가 항목 코드로 옮긴다
        RuleGroup mixed = (RuleGroup) only(map(Map.of("jobCd", "0013003,0013008")));
        assertThat(codes(mixed.children().get(0))).containsExactly("FARMER", "JOB_SEEKING", "STUDENT");
        assertThat(mixed.children().get(1)).isInstanceOf(RuleGroup.class);

        assertThat(codes(((RuleGroup) only(map(Map.of("jobCd", "0013006")))).children().get(0)))
                .containsExactly("FOUNDER");
        assertThat(codes(((RuleGroup) only(map(Map.of("jobCd", "0013004,0013005,0013007")))).children().get(0)))
                .containsExactly("DAILY_WORKER", "FREELANCER", "SHORT_TERM_WORKER");

        // "기타"는 뜻을 알 수 없어 옮기지 않고, 섞여 있으면 누구도 미충족으로 확정하지 않는다
        assertThat(attribute(only(map(Map.of("jobCd", "0013009"))))).isEqualTo(EligibilityAttribute.OTHER);
        RuleGroup withEtc = (RuleGroup) only(map(Map.of("jobCd", "0013001,0013009")));
        assertThat(codes(withEtc.children().get(0))).containsExactly("EMPLOYED");
        assertThat(attribute(withEtc.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);
    }

    @Test
    void 학력은_프로필_값으로_옮기고_대졸이면_석박사와_기타는_확인_필요로_넓힌다() {
        RuleGroup students = (RuleGroup) only(map(Map.of("schoolCd", "0049005,0049006")));
        assertThat(students.operator()).isEqualTo(LogicalOperator.OR);
        assertThat(codes(students.children().get(0))).containsExactly("UNIVERSITY_ENROLLED", "UNIVERSITY_GRADUATING");
        RuleGroup uncertain = (RuleGroup) students.children().get(1);
        assertThat(codes(uncertain.children().get(0))).containsExactly("OTHER");
        assertThat(attribute(uncertain.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);

        RuleGroup graduates = (RuleGroup) only(map(Map.of("schoolCd", "0049007")));
        assertThat(codes(((RuleGroup) graduates.children().get(1)).children().get(0)))
                .containsExactly("GRADUATE_SCHOOL", "OTHER");

        // "기타"가 섞이면 목록에 없는 학력도 대상일 수 있어 미충족으로 확정하지 않는다
        RuleGroup withEtc = (RuleGroup) only(map(Map.of("schoolCd", "0049005,0049009")));
        assertThat(withEtc.operator()).isEqualTo(LogicalOperator.OR);
        assertThat(codes(withEtc.children().get(0))).containsExactly("UNIVERSITY_ENROLLED");
        assertThat(attribute(withEtc.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);

        assertThat(attribute(only(map(Map.of("schoolCd", "0049009"))))).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(attribute(only(map(Map.of("schoolCd", "0049005,0049999"))))).isEqualTo(EligibilityAttribute.OTHER);
    }

    @Test
    void 혼인은_기혼_미혼만_옮기고_둘_다면_조건이_없다() {
        RuleGroup single = (RuleGroup) only(map(Map.of("mrgSttsCd", "0055002")));
        assertThat(codes(single.children().get(0))).containsExactly("SINGLE");
        assertThat(codes(((RuleGroup) single.children().get(1)).children().get(0))).containsExactly("OTHER");
        assertThat(map(Map.of("mrgSttsCd", "0055001,0055002")).rules().children()).isEmpty();
    }

    @Test
    void 연소득은_개인_소득_또는_확인_필요_줄글_소득은_원문을_남긴다() {
        RuleGroup annual = (RuleGroup) only(map(Map.of("earnCndSeCd", "0043002", "earnMaxAmt", "5000")));
        RuleCondition personal = (RuleCondition) annual.children().get(0);
        assertThat(personal.spec().attribute()).isEqualTo(EligibilityAttribute.PERSONAL_ANNUAL_INCOME);
        assertThat(personal.spec().operator()).isEqualTo(ComparisonOperator.LTE);
        assertThat(personal.spec().value()).isEqualTo(50_000_000L);
        assertThat(attribute(annual.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);

        RuleCondition text = (RuleCondition) only(map(Map.of("earnCndSeCd", "0043003", "earnEtcCn", "중위소득 120% 이하")));
        assertThat(text.spec().sourceExcerpt()).isEqualTo("소득: 중위소득 120% 이하");
        RuleCondition dash = (RuleCondition) only(map(Map.of("earnCndSeCd", "0043003", "earnEtcCn", "-")));
        assertThat(dash.spec().sourceExcerpt()).contains("공식 공고 확인");
    }

    @Test
    void 프로필에_없는_조건과_줄글_자격은_확인_필요로_남기되_해당_없음은_무시한다() {
        PolicySnapshot snapshot = map(Map.of("plcyMajorCd", "0011005", "addAplyQlfcCndCn", "해당 없음",
                "ptcpPrpTrgtCn", "기존 수혜자 제외"));
        assertThat(snapshot.rules().children()).extracting(n -> ((RuleCondition) n).spec().sourceExcerpt())
                .containsExactly("전공: 공학계열", "참여 제외 대상: 기존 수혜자 제외");
        assertThat(map(Map.of("addAplyQlfcCndCn", "해당사항 없음")).rules().children()).isEmpty();
    }

    @Test
    void 특화_대상은_옮길_수_있는_코드를_원문_확인_필요와_OR로_묶는다() {
        RuleGroup women = (RuleGroup) only(map(Map.of("sbizCd", "0014002")));
        assertThat(women.operator()).isEqualTo(LogicalOperator.OR);
        assertThat(women.children()).hasSize(2);
        assertThat(attribute(women.children().get(0))).isEqualTo(EligibilityAttribute.GENDER);
        assertThat(codes(women.children().get(0))).containsExactly("FEMALE");
        assertThat(((RuleCondition) women.children().get(1)).spec().sourceExcerpt()).isEqualTo("특화 대상: 여성");

        RuleGroup farmer = (RuleGroup) only(map(Map.of("sbizCd", "0014006")));
        assertThat(attribute(farmer.children().get(0))).isEqualTo(EligibilityAttribute.EMPLOYMENT_STATUS);
        assertThat(codes(farmer.children().get(0))).containsExactly("FARMER");
        assertThat(attribute(farmer.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);

        RuleGroup sme = (RuleGroup) only(map(Map.of("sbizCd", "0014001")));
        assertThat(attribute(sme.children().get(0))).isEqualTo(EligibilityAttribute.SPECIAL_TARGET);
        assertThat(codes(sme.children().get(0))).containsExactly("SME_EMPLOYEE");
        assertThat(attribute(sme.children().get(1))).isEqualTo(EligibilityAttribute.OTHER);

        RuleGroup soldier = (RuleGroup) only(map(Map.of("sbizCd", "0014007")));
        assertThat(codes(soldier.children().get(0))).containsExactly("SOLDIER");

        // 옮길 수 없는 코드가 섞여 있어도 "이 중 하나"라 같은 구조이고, 원문 문자열은 그대로 남긴다
        RuleGroup withEtc = (RuleGroup) only(map(Map.of("sbizCd", "0014001,0014009")));
        assertThat(withEtc.children()).hasSize(2);
        assertThat(codes(withEtc.children().get(0))).containsExactly("SME_EMPLOYEE");
        assertThat(((RuleCondition) withEtc.children().get(1)).spec().sourceExcerpt()).isEqualTo("특화 대상: 중소기업, 기타");

        RuleCondition untranslatable = (RuleCondition) only(map(Map.of("sbizCd", "0014008,0014009")));
        assertThat(untranslatable.spec().attribute()).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(untranslatable.spec().sourceExcerpt()).isEqualTo("특화 대상: 지역인재, 기타");

        assertThat(map(Map.of("sbizCd", "0014010")).rules().children()).isEmpty();
    }

    @Test
    void 설명만_바뀌면_해시가_같고_조건이_바뀌면_달라진다() {
        String base = map(Map.of("sprtTrgtMaxAge", "34")).contentHash();
        assertThat(map(Map.of("sprtTrgtMaxAge", "34", "plcyExplnCn", "문구 수정")).contentHash()).isEqualTo(base);
        assertThat(map(Map.of("sprtTrgtMaxAge", "39")).contentHash()).isNotEqualTo(base);
        assertThat(map(Map.of("sprtTrgtMaxAge", "34", "sbmsnDcmntCn", "1. 신청서\n2. 초본")).contentHash())
                .isNotEqualTo(base);
        assertThat(map(Map.of("sprtTrgtMaxAge", "34", "jobCd", "0013003,0013001")).contentHash())
                .isEqualTo(map(Map.of("sprtTrgtMaxAge", "34", "jobCd", "0013001,0013003")).contentHash());
    }

    @Test
    void 대분류는_옛_이름과_새_이름을_같은_분류로_묶고_모르는_값은_버린다() {
        assertThat(map(Map.of("lclsfNm", "금융･복지･문화")).categories()).containsExactly(PolicyCategory.WELFARE_CULTURE);
        assertThat(map(Map.of("lclsfNm", "복지문화")).categories()).containsExactly(PolicyCategory.WELFARE_CULTURE);
        assertThat(map(Map.of("lclsfNm", "일자리, 교육･직업훈련,일자리")).categories())
                .containsExactlyInAnyOrder(PolicyCategory.JOB, PolicyCategory.EDUCATION);
        assertThat(map(Map.of("lclsfNm", "새분류")).categories()).isEmpty();
        assertThat(map(Map.of()).categories()).isEmpty();
    }

    @Test
    void 대분류가_바뀌어도_버전_해시는_같다() {
        assertThat(map(Map.of("lclsfNm", "주거")).contentHash()).isEqualTo(map(Map.of("lclsfNm", "일자리")).contentHash());
    }

    private PolicySnapshot map(Map<String, String> overrides) {
        return mapper.map(JSON.convertValue(fields(overrides), YouthCenterPolicy.class), REGIONS);
    }

    private static Map<String, String> fields(Map<String, String> overrides) {
        Map<String, String> fields = new HashMap<>(Map.ofEntries(
                Map.entry("plcyNo", "20261119000000000001"), Map.entry("plcyNm", "테스트 정책"),
                Map.entry("zipCd", "11215"), Map.entry("aplyPrdSeCd", "0057002"), Map.entry("aplyYmd", ""),
                Map.entry("sprtTrgtMinAge", "0"), Map.entry("sprtTrgtMaxAge", "0"), Map.entry("jobCd", "0013010"),
                Map.entry("earnCndSeCd", "0043001"), Map.entry("schoolCd", "0049010"),
                Map.entry("mrgSttsCd", "0055003"), Map.entry("plcyMajorCd", "0011009"),
                Map.entry("sbizCd", "0014010"), Map.entry("lastMdfcnDt", "2026-11-19 18:03:03")));
        fields.putAll(overrides);
        return fields;
    }

    private static RuleNode only(PolicySnapshot snapshot) {
        assertThat(snapshot.rules().children()).hasSize(1);
        return snapshot.rules().children().getFirst();
    }

    private static Set<String> codes(RuleNode node) {
        return ((RuleCondition) node).spec().codes();
    }

    private static EligibilityAttribute attribute(RuleNode node) {
        return ((RuleCondition) node).spec().attribute();
    }

    // DB 없이 V2 migration의 지역 코드를 그대로 쓴다
    private static Set<String> regionCodesFromV2() {
        try {
            String sql = Files.readString(Path.of("src/main/resources/db/migration/V2__insert_regions.sql"));
            return Pattern.compile("'(\\d{10})'").matcher(sql).results()
                    .map(m -> m.group(1))
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void 재학_대상이면_졸업_예정자는_미충족이_아니라_확인_필요로_넓힌다() {
        RuleGroup university = (RuleGroup) only(map(Map.of("schoolCd", "0049005")));
        assertThat(codes(university.children().get(0))).containsExactly("UNIVERSITY_ENROLLED");
        assertThat(codes(((RuleGroup) university.children().get(1)).children().get(0)))
                .containsExactly("OTHER", "UNIVERSITY_GRADUATING");

        RuleGroup highSchool = (RuleGroup) only(map(Map.of("schoolCd", "0049002")));
        assertThat(codes(((RuleGroup) highSchool.children().get(1)).children().get(0)))
                .containsExactly("HIGH_SCHOOL_GRADUATING", "OTHER");
    }
}
