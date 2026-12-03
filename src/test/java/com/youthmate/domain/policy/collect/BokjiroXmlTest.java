package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.domain.policy.collect.BokjiroXml.Entry;
import org.junit.jupiter.api.Test;

class BokjiroXmlTest {

    @Test
    void 목록_응답의_서비스들과_상세_응답의_반복_목록을_읽는다() {
        Entry list = BokjiroXml.parse("""
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?><wantedList><totalCount>2</totalCount>
                <resultCode>0</resultCode>
                <servList><servId>WLF1</servId><servNm>청년월세 지원</servNm><servDtlLink>https://x/a?id=1&amp;t=01</servDtlLink></servList>
                <servList><servId>WLF2</servId><servNm>청년 저축</servNm></servList></wantedList>""");
        assertThat(list.get("totalCount")).isEqualTo("2");
        assertThat(list.list("servList")).extracting(e -> e.get("servId")).containsExactly("WLF1", "WLF2");
        assertThat(list.list("servList").get(0).get("servDtlLink")).isEqualTo("https://x/a?id=1&t=01");

        Entry detail = BokjiroXml.parse("""
                <wantedDtl><servId>WLF1</servId><slctCritCn>  </slctCritCn>
                <applmetList><servSeDetailLink>주민센터 신청</servSeDetailLink></applmetList>
                <applmetList><servSeDetailLink>시청 심사</servSeDetailLink></applmetList></wantedDtl>""");
        assertThat(detail.get("slctCritCn")).isNull();
        assertThat(detail.list("applmetList")).extracting(e -> e.get("servSeDetailLink"))
                .containsExactly("주민센터 신청", "시청 심사");
        assertThat(detail.list("inqplCtadrList")).isEmpty();
    }

    @Test
    void 외부_엔티티는_읽지_않고_형식이_틀리면_예외로_알린다() {
        assertThatThrownBy(() -> BokjiroXml.parse("""
                <?xml version="1.0"?><!DOCTYPE a [<!ENTITY x SYSTEM "file:///etc/passwd">]><a>&x;</a>"""))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> BokjiroXml.parse("<a><b></a>")).isInstanceOf(IllegalStateException.class);
    }
}
