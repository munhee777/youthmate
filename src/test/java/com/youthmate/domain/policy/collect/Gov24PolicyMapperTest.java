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
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class Gov24PolicyMapperTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<String, String> REGIONS = Map.of(
            "경기도", "4100000000", "경기도 고양시", "4128000000", "서울특별시", "1100000000");

    private final Gov24PolicyMapper mapper = new Gov24PolicyMapper();

    @Test
    void 좁은_청년_연령이나_청년_언급만_수집_대상이다() {
        assertThat(Gov24PolicyMapper.isYouthTarget(list("일자리 지원", "누구나"), conditions(19, 39))).isTrue();
        assertThat(Gov24PolicyMapper.isYouthTarget(list("월세 지원", "청년 가구"), conditions(0, 120))).isTrue();
        assertThat(Gov24PolicyMapper.isYouthTarget(list("어르신 지원", "누구나"), conditions(18, 120))).isFalse();
        assertThat(Gov24PolicyMapper.isYouthTarget(list("아동 지원", "누구나"), conditions(0, 18))).isFalse();
    }

    @Test
    void 연령과_근로자_표시는_판정_조건으로_옮기고_지원대상_원문은_항상_확인_필요로_남긴다() {
        ObjectNode c = conditions(19, 39);
        c.put("JA0326", "Y");
        for (String allYes : List.of("JA0101", "JA0102", "JA0201", "JA0202", "JA0203", "JA0204", "JA0205", "JA0410")) {
            c.put(allYes, "Y");
        }
        ObjectNode l = list("청년 일자리 지원", "고양시 거주 청년 근로자");
        l.put("소관기관유형", "시군구").put("소관기관명", "경기도  고양시").put("신청기한", "2026.02.02~2026.11.30")
                .put("서비스분야", "고용·창업").put("수정일시", "20261026152503");

        PolicySnapshot snapshot = mapper.map(new Gov24PolicyMapper.Service(l, detail(), c), REGIONS, null);

        assertThat(snapshot.externalId()).isEqualTo("S1");
        assertThat(snapshot.content().regionScopeType()).isEqualTo(RegionScopeType.INCLUDED_REGIONS);
        assertThat(snapshot.regionCodes()).containsExactly("4128000000");
        assertThat(snapshot.content().applicationPeriodType()).isEqualTo(ApplicationPeriodType.FIXED_PERIOD);
        assertThat(snapshot.content().applicationStartDate()).isEqualTo(LocalDate.of(2026, 2, 2));
        assertThat(snapshot.content().applicationEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(snapshot.categories()).containsExactly(PolicyCategory.JOB);
        assertThat(snapshot.content().applicationMethod()).isEqualTo("신청기한: 2026.02.02~2026.11.30\n\n온라인 신청\n\n접수기관: 고양시청");

        List<RuleNode> rules = snapshot.rules().children();
        assertThat(rules).hasSize(2 + 1);
        RuleCondition age = (RuleCondition) rules.get(0);
        assertThat(age.spec().attribute()).isEqualTo(EligibilityAttribute.AGE);
        assertThat(age.spec().operator()).isEqualTo(ComparisonOperator.BETWEEN);
        assertThat(age.spec().value()).isEqualTo(19L);
        assertThat(age.spec().valueUpper()).isEqualTo(39L);
        RuleGroup employment = (RuleGroup) rules.get(1);
        assertThat(employment.operator()).isEqualTo(LogicalOperator.OR);
        assertThat(((RuleCondition) employment.children().get(0)).spec().attribute())
                .isEqualTo(EligibilityAttribute.EMPLOYMENT_STATUS);
        assertThat(excerpt(rules.get(2))).isEqualTo("지원대상: 고양시 거주 청년 근로자");
    }

    @Test
    void 섞인_대상_특성과_일부_소득_구간은_좁히지_않고_확인_필요로_둔다() {
        ObjectNode c = conditions(18, 120);
        c.put("JA0302", "Y").put("JA0326", "Y").put("JA0201", "Y").put("JA0202", "Y");
        ObjectNode l = list("청년 출산 지원", "임산부");
        l.put("소관기관유형", "중앙행정기관").put("소관기관명", "보건복지부").put("신청기한", "출생일로부터 1년 이내");

        PolicySnapshot snapshot = mapper.map(new Gov24PolicyMapper.Service(l, null, c), REGIONS, null);

        assertThat(snapshot.content().regionScopeType()).isEqualTo(RegionScopeType.NATIONWIDE);
        assertThat(snapshot.content().applicationPeriodType()).isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
        assertThat(snapshot.content().applicationMethod()).startsWith("신청기한: 출생일로부터 1년 이내");
        List<RuleNode> rules = snapshot.rules().children();
        assertThat(((RuleCondition) rules.get(0)).spec().operator()).isEqualTo(ComparisonOperator.GTE);
        assertThat(rules.subList(1, rules.size())).extracting(Gov24PolicyMapperTest::excerpt).containsExactly(
                "대상 특성: 임산부·근로자/직장인", "기준 중위소득: 0~50%·51~75%", "지원대상: 임산부");
    }

    @Test
    void 성별은_한쪽만_표시됐을_때만_판정_조건이_되고_원문_확인_필요로_남기지_않는다() {
        for (var expected : java.util.Map.of("JA0101", "MALE", "JA0102", "FEMALE").entrySet()) {
            PolicySnapshot one = mapper.map(new Gov24PolicyMapper.Service(list("청년 지원", "청년"), null,
                    conditions(19, 39).put(expected.getKey(), "Y")), REGIONS, null);
            assertThat(one.rules().children()).anyMatch(n -> n instanceof RuleCondition c
                    && c.spec().attribute() == EligibilityAttribute.GENDER
                    && c.spec().codes().equals(Set.of(expected.getValue())));
            assertThat(one.rules().children()).extracting(Gov24PolicyMapperTest::excerpt)
                    .noneMatch(t -> t != null && t.startsWith("성별"));
        }
        PolicySnapshot both = mapper.map(new Gov24PolicyMapper.Service(list("청년 지원", "청년"), null,
                conditions(19, 39).put("JA0101", "Y").put("JA0102", "Y")), REGIONS, null);
        assertThat(both.rules().children()).noneMatch(n -> n instanceof RuleCondition c
                && c.spec().attribute() == EligibilityAttribute.GENDER);
    }

    @Test
    void 여성으로_표시됐어도_원문이_부모_대상이면_성별로_미충족_처리하지_않는다() {
        for (String target : List.of("출생아의 부 또는 모", "모 또는 부", "영유아의 부·모", "신생아의 부모")) {
            assertThat(hasGender(target)).as(target).isFalse();
        }
        for (String target : List.of("임산부, 모유수유부", "결혼이주여성과 시부모", "임신부")) {
            assertThat(hasGender(target)).as(target).isTrue();
        }
    }

    private boolean hasGender(String target) {
        return mapper.map(new Gov24PolicyMapper.Service(list("출산 지원", target), null,
                        conditions(18, 44).put("JA0102", "Y")), REGIONS, null).rules().children().stream()
                .anyMatch(n -> ((RuleCondition) n).spec().attribute() == EligibilityAttribute.GENDER);
    }

    @Test
    void 자립준비청년의_좁은_나이는_확인_필요로_둔다() {
        PolicySnapshot snapshot = mapper.map(new Gov24PolicyMapper.Service(
                list("자립정착금 지원", "보호종료 5년 이내 청년"), null, conditions(18, 19)), REGIONS, null);
        assertThat(snapshot.rules().children()).extracting(Gov24PolicyMapperTest::excerpt)
                .containsExactly("나이: 만 18~19세(보호종료 당시 나이일 수 있음)", "지원대상: 보호종료 5년 이내 청년");
    }

    @Test
    void 지역을_알_수_없는_기관과_제한_없는_연령은_좁히지_않는다() {
        ObjectNode l = list("청년 주택", "청년");
        l.put("소관기관유형", "지방공기업").put("소관기관명", "서울주택도시공사").put("신청기한", "상시신청");

        PolicySnapshot snapshot = mapper.map(new Gov24PolicyMapper.Service(l, null, conditions(0, 120)), REGIONS, null);

        assertThat(snapshot.content().regionScopeType()).isEqualTo(RegionScopeType.UNSPECIFIED);
        assertThat(snapshot.content().applicationPeriodType()).isEqualTo(ApplicationPeriodType.ALWAYS_OPEN);
        assertThat(snapshot.rules().children()).extracting(Gov24PolicyMapperTest::excerpt)
                .containsExactly("지원대상: 청년");
    }

    @Test
    void 날짜_범위_표기_여러_가지를_읽고_거꾸로_된_범위는_미정으로_둔다() {
        assertThat(Gov24PolicyMapper.mapPeriod("2026. 1. 27. ~ 2026. 12. 31. / 조기 마감될 수 있음"))
                .isEqualTo(new Gov24PolicyMapper.Period(ApplicationPeriodType.FIXED_PERIOD,
                        LocalDate.of(2026, 1, 27), LocalDate.of(2026, 12, 31)));
        assertThat(Gov24PolicyMapper.mapPeriod("2026.8.3.(월) 09:00~ 2026. 8.14.(금) 17:00").end())
                .isEqualTo(LocalDate.of(2026, 8, 14));
        assertThat(Gov24PolicyMapper.mapPeriod("2026.01.15.~2025.12.15.").type())
                .isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
    }

    @Test
    void 날짜로_읽어도_신청기한_원문을_남기고_상시는_남기지_않는다() {
        String raw = "2026. 3. 3. ~ 3. 20. (예산 소진 시 조기 종료)";
        assertThat(methodOf(raw)).startsWith("신청기한: " + raw);
        assertThat(methodOf("상시신청")).doesNotContain("신청기한");
    }

    private String methodOf(String deadline) {
        var service = new Gov24PolicyMapper.Service(list("청년 지원", "청년").put("신청기한", deadline), null,
                JSON.createObjectNode());
        return new Gov24PolicyMapper().map(service, Map.of(), null).content().applicationMethod();
    }

    @Test
    void 끝_연도를_생략했거나_년월일로_쓴_범위도_읽는다() {
        assertPeriod("2026. 3. 3. ~ 3. 16.", LocalDate.of(2026, 3, 3), LocalDate.of(2026, 3, 16));
        assertPeriod("2026.04.06.(월) 10:00~04.24.(금) 18:00", LocalDate.of(2026, 4, 6), LocalDate.of(2026, 4, 24));
        assertPeriod("2026. 8. 10.(월) 09시~8.21.(금) 18시", LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 21));
        assertPeriod("2026.4.1.~.4.14. / 하반기 8월중 예정", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 14));
        assertPeriod("2026년 3월 30일(월) 09:00 ~ 5월 29일(금) 16:00",
                LocalDate.of(2026, 3, 30), LocalDate.of(2026, 5, 29));
        assertPeriod("2025/1/10~2025/12/12", LocalDate.of(2025, 1, 10), LocalDate.of(2025, 12, 12));
    }

    @Test
    void 날짜를_확정할_수_없는_범위는_미정으로_둔다() {
        for (String raw : List.of("2026년 3월 ~ 12월 (예정)", "2026. 1.  ~ 2026. 1. (연도별 상이)",
                "2026.02.02.(월) ~ 예산 소진 시까지", "2026.4.~ 12.  매월 1~10일 신청",
                "2026. 12. 1. ~ 1. 31.", "2026. 3. 1. ~ 2027. 2.", "2026.3.1. ~ 12월 중",
                "2024년 5~6월, 9~12월")) {
            assertThat(Gov24PolicyMapper.mapPeriod(raw).type()).as(raw)
                    .isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
        }
    }

    @Test
    void 여러_회차는_오늘_이후에_끝나는_첫_회차를_고르고_모두_지났으면_마지막_회차를_고른다() {
        String raw = "(1차) '26. 2. 25.(수) ~ 6. 30.(화) / (2차) '26. 8. 10.(월) ~ 11.30.(월) ※1차 발급 후 회수";
        var first = new Gov24PolicyMapper.Period(ApplicationPeriodType.FIXED_PERIOD,
                LocalDate.of(2026, 2, 25), LocalDate.of(2026, 6, 30));
        var second = new Gov24PolicyMapper.Period(ApplicationPeriodType.FIXED_PERIOD,
                LocalDate.of(2026, 8, 10), LocalDate.of(2026, 11, 30));
        assertThat(Gov24PolicyMapper.mapPeriod(raw, LocalDate.of(2026, 1, 1))).isEqualTo(first);
        assertThat(Gov24PolicyMapper.mapPeriod(raw, LocalDate.of(2026, 6, 30))).isEqualTo(first);
        assertThat(Gov24PolicyMapper.mapPeriod(raw, LocalDate.of(2026, 7, 1))).isEqualTo(second);
        assertThat(Gov24PolicyMapper.mapPeriod(raw, LocalDate.of(2026, 12, 7))).isEqualTo(second);
        // 한 회차만 날짜로 읽혀도 그 회차를 쓴다(앞 범위가 거꾸로면 건너뜀)
        assertThat(Gov24PolicyMapper.mapPeriod("2026.5.1.~2026.4.1. / 2026.8.1.~8.20.", LocalDate.of(2026, 1, 1)).start())
                .isEqualTo(LocalDate.of(2026, 8, 1));
    }

    private static void assertPeriod(String raw, LocalDate start, LocalDate end) {
        assertThat(Gov24PolicyMapper.mapPeriod(raw)).as(raw)
                .isEqualTo(new Gov24PolicyMapper.Period(ApplicationPeriodType.FIXED_PERIOD, start, end));
    }

    @Test
    void 공통_코드_그룹은_전부_Y거나_해당사항없음이면_제한이_없다() {
        ObjectNode c = JSON.createObjectNode();
        c.put("JA0404", "Y").put("JA0410", "Y");
        assertThat(Gov24Codes.HOUSEHOLD.restricted(c)).isEmpty();
        c.remove("JA0410");
        assertThat(Gov24Codes.HOUSEHOLD.restricted(c)).isEqualTo(Set.of("JA0404"));
    }

    private static String excerpt(RuleNode node) {
        return ((RuleCondition) node).spec().sourceExcerpt();
    }

    private static ObjectNode list(String name, String target) {
        return JSON.createObjectNode().put("서비스ID", "S1").put("서비스명", name).put("지원대상", target)
                .put("신청방법", "방문신청").put("접수기관", "고양시청");
    }

    private static ObjectNode detail() {
        return JSON.createObjectNode().put("서비스ID", "S1").put("신청방법", "온라인 신청").put("접수기관명", "고양시청")
                .put("구비서류", "해당없음");
    }

    private static ObjectNode conditions(int start, int end) {
        return JSON.createObjectNode().put("서비스ID", "S1").put("JA0110", start).put("JA0111", end);
    }

    @Test
    void 구직자_대상이면_학생은_미충족이_아니라_확인_필요이고_근로자_대상이면_그대로다() {
        assertThat(employmentFallback("JA0327")).containsExactly("OTHER", "STUDENT");
        assertThat(employmentFallback("JA0326")).containsExactly("OTHER");
    }

    private List<String> employmentFallback(String code) {
        ObjectNode c = conditions(19, 39);
        c.put(code, "Y");
        RuleGroup target = (RuleGroup) mapper.map(new Gov24PolicyMapper.Service(list("청년 지원", "청년"), detail(), c), REGIONS, null)
                .rules().children().get(1);
        RuleGroup fallback = (RuleGroup) target.children().get(1);
        return List.copyOf(((RuleCondition) fallback.children().get(0)).spec().codes());
    }
}
