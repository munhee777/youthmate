package com.youthmate.domain.policy.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.region.dto.RegionName;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class QueryRegionTest {

    private static final List<RegionName> REGIONS = List.of(
            sido("11", "서울특별시"), sido("12", "전남광주통합특별시"), sido("26", "부산광역시"),
            sido("41", "경기도"), sido("44", "충청남도"), sido("47", "경상북도"), sido("48", "경상남도"),
            sido("52", "전북특별자치도"), sido("36", "세종특별자치시"),
            sigungu("3611", "세종특별자치시", "세종특별자치시"),
            sigungu("1114", "중구", "서울특별시"), sigungu("2611", "중구", "부산광역시"),
            sigungu("2635", "해운대구", "부산광역시"), sigungu("1211", "동구", "전남광주통합특별시"),
            sigungu("2617", "동구", "부산광역시"), sigungu("4128", "고양시", "경기도"),
            sigungu("4161", "광주시", "경기도"), sigungu("4481", "예산군", "충청남도"),
            sigungu("4782", "청도군", "경상북도"), sigungu("5273", "무주군", "전북특별자치도"));

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "서울 청년 월세 | 11 | 서울특별시",
            "서울에 사는 청년 | 11 | 서울특별시",
            "서울에서 자취 | 11 | 서울특별시",
            "서울특별시의 지원 | 11 | 서울특별시",
            "경남 청년 | 48 | 경상남도",
            "경기도 청년 교통비 | 41 | 경기도",
            "부산 중구 | 2611 | 부산광역시 중구",
            "해운대구 월세 | 2635 | 부산광역시 해운대구",
            "경기 광주시 | 4161 | 경기도 광주시",
            "광주 동구 | 1211 | 전남광주통합특별시 동구",
            "고양시 청년 | 4128 | 경기도 고양시",
            "예산군 청년 | 4481 | 충청남도 예산군",
            "세종특별자치시 청년 | 36 | 세종특별자치시",
            "세종 월세 | 36 | 세종특별자치시",
            "서울, 서울에 사는 청년 | 11 | 서울특별시",
            "서울 서울대 근처 | 11 | 서울특별시",
    })
    void 검색어의_지역을_읽는다(String query, String code, String name) {
        assertThat(QueryRegion.detect(query, REGIONS)).contains(new QueryRegion.Match(code, name));
    }

    @ParameterizedTest
    @CsvSource({
            "중구", "광주", "광주에 사는 청년", "광주시 청년", "경기", "경기 침체", "고양이 사료 추천", "청도계",
            "무주택 청년 전세자금", "예산", "예산에 맞는 지원", "서울대 장학금", "서울 부산 청년", "서울 해운대구",
            "해운대구 고양시", "청년 월세", "서울 광주 청년", "부산 광주 청년", "경기 부산", "서울에서 경기 출퇴근",
            "서울 부산에서는", "서울이랑 부산", "서울과 부산", "서울에서 부산으로 이사", "서울·부산 청년",
            "부산 말고 다른 지역", "서울 말고 지원", "서울 아닌 지역 청년", "부산 빼고", "서울 제외 지원",
            "서울 광주광역시 청년", "'광주, 동구'",
    })
    void 애매하거나_일부만_같으면_지역으로_보지_않는다(String query) {
        assertThat(QueryRegion.detect(query, REGIONS)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"서울, 부산 청년", "서울, 해운대구", "서울,부산"})
    void 구두점이_붙은_다른_지역이_있으면_좁히지_않는다(String query) {
        assertThat(QueryRegion.detect(query, REGIONS)).isEmpty();
    }

    private static RegionName sido(String code, String name) {
        return new RegionName(code, name, null);
    }

    private static RegionName sigungu(String code, String name, String parentName) {
        return new RegionName(code, name, parentName);
    }
}
