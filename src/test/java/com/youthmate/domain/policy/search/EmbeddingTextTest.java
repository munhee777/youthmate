package com.youthmate.domain.policy.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class EmbeddingTextTest {

    private static final String MODEL = "text-embedding-3-small";

    @Test
    void 발췌_순서와_중복_공백이_달라도_같은_글과_해시가_나온다() {
        String a = EmbeddingText.build("청년 월세", "국토부", "월세 지원", "월 20만 원",
                List.of("무주택자", "부모와 따로 사는 청년", "무주택자"));
        String b = EmbeddingText.build(" 청년  월세 ", "국토부", "월세\n지원", "월 20만 원",
                List.of("부모와 따로  사는 청년", "무주택자"));

        assertThat(a).isEqualTo(b).isEqualTo("청년 월세\n국토부\n월세 지원\n월 20만 원\n무주택자\n부모와 따로 사는 청년");
        assertThat(EmbeddingText.hash(MODEL, a)).isEqualTo(EmbeddingText.hash(MODEL, b)).hasSize(64);
    }

    @Test
    void 설명과_지원_내용이_같으면_한_번만_넣고_빈_값은_뺀다() {
        assertThat(EmbeddingText.build("제목", null, "같은 내용", " 같은  내용 ", List.of()))
                .isEqualTo("제목\n같은 내용");
    }

    @Test
    void 형식_버전이나_모델이_바뀌면_해시가_바뀐다() {
        String text = "제목\n설명";
        assertThat(EmbeddingText.hash("2", MODEL, text)).isNotEqualTo(EmbeddingText.hash("1", MODEL, text));
        assertThat(EmbeddingText.hash("other-model", text)).isNotEqualTo(EmbeddingText.hash(MODEL, text));
    }

    @Test
    void 사천_자를_넘으면_뒤쪽_발췌부터_잘린다() {
        String description = "가".repeat(3000);
        String text = EmbeddingText.build("제목", "기관", description, null, List.of("나".repeat(2000), "다".repeat(10)));

        assertThat(text).hasSize(EmbeddingText.MAX_LENGTH).startsWith("제목\n기관\n" + description).doesNotContain("다");
    }
}
