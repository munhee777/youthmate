package com.youthmate.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.eligibility.enums.QuestionKind;
import org.junit.jupiter.api.Test;

class ConditionQuestionsTest {

    @Test
    void 라벨_CR_목록_기호_공백을_정리한다() {
        String raw = "지원대상:  ○ 만 19세   이상\r\n\r\n❍ 무주택자\n- 소득 5천만원 이하 \n  ▸ 부모와 따로 거주";

        assertThat(ConditionQuestions.tidy(raw))
                .isEqualTo("만 19세 이상\n무주택자\n소득 5천만원 이하\n부모와 따로 거주");
    }

    @Test
    void 숫자와_부정어와_뜻이_있는_라벨은_건드리지_않는다() {
        assertThat(ConditionQuestions.tidy("참여 제외 대상: 재학생은 제외")).isEqualTo("참여 제외 대상: 재학생은 제외");
        assertThat(ConditionQuestions.tidy("18:00 이후 근무하지 않은 사람")).isEqualTo("18:00 이후 근무하지 않은 사람");
        assertThat(ConditionQuestions.tidy("-5% 감소한 소득이 없는 사람")).isEqualTo("-5% 감소한 소득이 없는 사람");
        assertThat(ConditionQuestions.tidy("1) 만 39세 이하\n2) 주택을 소유하지 않은 사람"))
                .isEqualTo("1) 만 39세 이하\n2) 주택을 소유하지 않은 사람");
    }

    @Test
    void 허용한_세_라벨만_떼고_다른_라벨은_남긴다() {
        assertThat(ConditionQuestions.tidy("추가 자격 : 무주택 청년")).isEqualTo("무주택 청년");
        assertThat(ConditionQuestions.tidy("선정기준: 중위소득 150% 이하")).isEqualTo("중위소득 150% 이하");
        assertThat(ConditionQuestions.tidy("소득: 중위소득 150% 이하")).isEqualTo("소득: 중위소득 150% 이하");
        assertThat(ConditionQuestions.tidy("학력: 대학교 재학생")).isEqualTo("학력: 대학교 재학생");
        assertThat(ConditionQuestions.tidy("무주택 세대주: 만 39세 이하")).isEqualTo("무주택 세대주: 만 39세 이하");
    }

    @Test
    void 정리하면_빈_글이_되는_원문은_원문을_쓴다() {
        assertThat(ConditionQuestions.tidy("지원대상:  ")).isEqualTo("지원대상:");
    }

    @Test
    void 내용_없이_기타만_온_조건은_묻지_않는다() {
        for (String text : new String[]{"학력: 기타", "학력: 대학 재학, 기타", "취업 상태: 재직자, 기타", "전공: 기타", "특화 대상: 기타"}) {
            assertThat(ConditionQuestions.classify(text)).as(text).isEqualTo(QuestionKind.NOT_ASKABLE);
        }
        assertThat(ConditionQuestions.classify("전공: 공학계열, 기타")).isEqualTo(QuestionKind.CONDITION);
        assertThat(ConditionQuestions.classify("특화 대상: 기초생활수급자, 기타")).isEqualTo(QuestionKind.SENSITIVE);
    }

    @Test
    void 일반_조건이고_정리_뒤_100자_이상인_원문만_다듬는다() {
        String longText = "추가 자격: " + "청년 ".repeat(40);
        assertThat(ConditionQuestions.needsRewrite(longText)).isTrue();
        assertThat(ConditionQuestions.needsRewrite("추가 자격: 무주택 청년")).isFalse();
        assertThat(ConditionQuestions.needsRewrite("참여 제외 대상: " + "청년 ".repeat(40))).isFalse();
        assertThat(ConditionQuestions.needsRewrite("추가 자격: 장애인 " + "청년 ".repeat(40))).isFalse();
        // 라벨은 길이에서 빠진다
        assertThat(ConditionQuestions.needsRewrite("지원대상: " + "가".repeat(95))).isFalse();
        assertThat(ConditionQuestions.needsRewrite("지원대상: " + "가".repeat(100))).isTrue();
    }
}
