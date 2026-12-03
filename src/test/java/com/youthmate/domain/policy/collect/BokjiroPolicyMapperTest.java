package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.collect.BokjiroClient.Kind;
import com.youthmate.domain.policy.collect.BokjiroXml.Entry;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleCondition;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BokjiroPolicyMapperTest {

    private static final Map<String, String> REGIONS = Map.of("경기도", "4100000000",
            "경기도 수원시", "4111000000", "서울특별시", "1100000000");
    private final BokjiroPolicyMapper mapper = new BokjiroPolicyMapper();

    @Test
    void 중앙부처_서비스는_전국_대상이고_지원대상_원문은_확인_필요_조건으로_남긴다() {
        Entry list = BokjiroXml.parse("""
                <wantedList><servList><servId>WLF00004661</servId><servNm>청년월세 지원사업</servNm>
                <intrsThemaArray>주거</intrsThemaArray><servDtlLink>https://www.bokjiro.go.kr/a?id=1&amp;t=01</servDtlLink>
                </servList></wantedList>""").list("servList").get(0);
        Entry detail = BokjiroXml.parse("""
                <wantedDtl><servId>WLF00004661</servId><servNm>청년월세 지원사업</servNm><jurMnofNm>국토교통부 청년주거정책과</jurMnofNm>
                <tgtrDtlCn>만 19~34세 무주택 청년</tgtrDtlCn><slctCritCn>지원대상의 내용을 참고해주시기 바랍니다.</slctCritCn>
                <alwServCn>월 최대 20만원</alwServCn><wlfareInfoOutlCn>월세 부담을 덜어 줍니다</wlfareInfoOutlCn>
                <applmetList><servSeDetailLink>주민센터에서 신청</servSeDetailLink></applmetList>
                <applmetList><servSeDetailLink>주민센터에서 신청</servSeDetailLink></applmetList>
                <inqplCtadrList><servSeDetailNm>국토교통부</servSeDetailNm><servSeDetailLink>1599-0001</servSeDetailLink></inqplCtadrList>
                </wantedDtl>""");

        PolicySnapshot s = mapper.map(Kind.CENTRAL, list, detail, REGIONS);

        assertThat(s.externalId()).isEqualTo("WLF00004661");
        assertThat(s.sourceUrl()).isEqualTo("https://www.bokjiro.go.kr/a?id=1&t=01");
        assertThat(s.content().regionScopeType()).isEqualTo(RegionScopeType.NATIONWIDE);
        assertThat(s.content().applicationPeriodType()).isEqualTo(ApplicationPeriodType.TO_BE_ANNOUNCED);
        assertThat(s.content().agencyName()).isEqualTo("국토교통부 청년주거정책과");
        assertThat(s.content().description()).isEqualTo("월세 부담을 덜어 줍니다");
        assertThat(s.content().applicationMethod()).isEqualTo("신청 절차\n주민센터에서 신청\n\n문의\n국토교통부 1599-0001");
        assertThat(s.categories()).containsExactly(PolicyCategory.HOUSING);
        // 선정기준이 "지원대상 참고"뿐이면 같은 조건을 반복하지 않는다
        assertThat(s.rules().children()).hasSize(1);
        RuleCondition target = (RuleCondition) s.rules().children().get(0);
        assertThat(target.spec().attribute()).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(target.spec().manualReviewRequired()).isTrue();
        assertThat(target.spec().sourceExcerpt()).isEqualTo("지원대상: 만 19~34세 무주택 청년");
    }

    @Test
    void 지자체_서비스는_시군구로_지역을_정하고_시행_기간과_수정일을_남긴다() {
        Entry list = BokjiroXml.parse("""
                <wantedList><servList><servId>WLF00005418</servId><servNm>청년 이자지원</servNm>
                <intrsThemaNmArray>서민금융, 일자리</intrsThemaNmArray></servList></wantedList>""").list("servList").get(0);
        Entry detail = BokjiroXml.parse("""
                <wantedDtl><servId>WLF00005418</servId><servNm>청년 이자지원</servNm><ctpvNm>경기도</ctpvNm><sggNm>수원시</sggNm>
                <bizChrDeptNm>경기도 수원시 도시재생과</bizChrDeptNm><enfcBgngYmd>20220201</enfcBgngYmd>
                <enfcEndYmd>99991231</enfcEndYmd><lastModYmd>20261126</lastModYmd><aplyMtdNm>인터넷</aplyMtdNm>
                <aplyMtdCn>공고 시 신청</aplyMtdCn><sprtTrgtCn>수원시 청년</sprtTrgtCn><slctCritCn>만 18~39세</slctCritCn>
                </wantedDtl>""");

        PolicySnapshot s = mapper.map(Kind.LOCAL, list, detail, REGIONS);

        assertThat(s.content().regionScopeType()).isEqualTo(RegionScopeType.INCLUDED_REGIONS);
        assertThat(s.regionCodes()).containsExactly("4111000000");
        assertThat(s.content().applicationMethod())
                .isEqualTo("공고 시 신청\n\n신청 경로: 인터넷\n\n시행 기간: 2022-02-01 ~ 종료일 미정");
        assertThat(s.sourceModifiedAt()).isEqualTo(Instant.parse("2026-11-25T15:00:00Z"));
        assertThat(s.categories()).containsExactlyInAnyOrder(PolicyCategory.WELFARE_CULTURE, PolicyCategory.JOB);
        assertThat(s.rules().children()).extracting(n -> ((RuleCondition) n).spec().sourceExcerpt())
                .containsExactly("지원대상: 수원시 청년", "선정기준: 만 18~39세");
    }

    @Test
    void 일반구는_상위_시로_넓히고_모르는_지역은_확인_필요로_둔다() {
        assertThat(BokjiroPolicyMapper.mapRegion("경기도", "수원시 장안구", REGIONS).codes()).containsExactly("4111000000");
        assertThat(BokjiroPolicyMapper.mapRegion("경기도", "", REGIONS).codes()).containsExactly("4100000000");
        assertThat(BokjiroPolicyMapper.mapRegion("경기도", "없는시", REGIONS).codes()).containsExactly("4100000000");
        assertThat(BokjiroPolicyMapper.mapRegion("없는도", "없는시", REGIONS).scope()).isEqualTo(RegionScopeType.UNSPECIFIED);
        assertThat(BokjiroPolicyMapper.mapRegion(null, "수원시", REGIONS).scope()).isEqualTo(RegionScopeType.UNSPECIFIED);
    }

    @Test
    void 대상_글이_하나도_없어도_조건이_비지_않게_확인_필요_조건을_둔다() {
        Entry list = BokjiroXml.parse("<wantedList><servList><servId>WLF9</servId></servList></wantedList>")
                .list("servList").get(0);
        Entry detail = BokjiroXml.parse("<wantedDtl><servId>WLF9</servId><tgtrDtlCn>해당없음</tgtrDtlCn></wantedDtl>");

        PolicySnapshot s = mapper.map(Kind.CENTRAL, list, detail, REGIONS);

        assertThat(s.rules().children()).hasSize(1);
        assertThat(((RuleCondition) s.rules().children().get(0)).spec().manualReviewRequired()).isTrue();
        assertThat(s.content().title()).isEqualTo("복지로 서비스 WLF9");
        assertThat(s.categories()).isEqualTo(java.util.Set.of(PolicyCategory.WELFARE_CULTURE));
        assertThat(s.content().applicationMethod()).isNull();
        assertThat(s.sourceUrl()).isEqualTo(
                "https://www.bokjiro.go.kr/ssis-tbu/twataa/wlfareInfo/moveTWAT52011M.do?wlfareInfoId=WLF9&wlfareInfoReldBztpCd=01");
    }
}
