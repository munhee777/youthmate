package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.entity.PolicyChecklistItem.Spec;
import com.youthmate.domain.policy.enums.ChecklistItemType;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChecklistExtractorTest {

    @Test
    void 한_층짜리_연번_목록은_줄마다_서류_항목으로_나눈다() {
        assertThat(ChecklistExtractor.splitCleanList("1. 신청서 (붙임 1)\n2. 개인정보 동의서\n 3. 주민등록초본 "))
                .containsExactly("신청서 (붙임 1)", "개인정보 동의서", "주민등록초본");
        assertThat(ChecklistExtractor.splitCleanList("① 시범사업 신청서\n② 서약서")).containsExactly("시범사업 신청서", "서약서");
        assertThat(ChecklistExtractor.splitCleanList("가. 주민등록초본 1부\n나. 신청서 1부"))
                .containsExactly("주민등록초본 1부", "신청서 1부");
    }

    @Test
    void 제목이_섞이거나_한_줄에_이어_쓰거나_번호가_어긋나면_나누지_않는다() {
        assertThat(ChecklistExtractor.splitCleanList("○ 필수 신청서류\n① 신청서\n② 신분증")).isEmpty();
        assertThat(ChecklistExtractor.splitCleanList("1. 참여신청서   2. 사업계획서\n3. 동의서")).isEmpty();
        assertThat(ChecklistExtractor.splitCleanList("1. 신청서\n3. 동의서")).isEmpty();
        assertThat(ChecklistExtractor.splitCleanList("1. 신청서")).isEmpty();
        assertThat(ChecklistExtractor.splitCleanList("신청서, 이용자 유의사항 안내동의서 등")).isEmpty();
    }

    @Test
    void 절차_항목은_항상_만들고_나누지_못한_서류는_원문_한_항목으로_담는다() {
        List<Spec> items = ChecklistExtractor.extract("온라인 신청", "https://apply.example", "○ 필수\n① 신청서");
        assertThat(items).extracting(Spec::type).containsExactly(
                ChecklistItemType.PROCEDURE, ChecklistItemType.DOCUMENT, ChecklistItemType.PROCEDURE);
        assertThat(items.get(1).description()).isEqualTo("○ 필수\n① 신청서");
        assertThat(items.get(2).description()).isEqualTo("https://apply.example");

        assertThat(ChecklistExtractor.extract("방문 신청", null, null)).extracting(Spec::title)
                .containsExactly("자격 조건과 신청 방법 확인", "공식 신청처에서 신청");
    }

    @Test
    void AI_서류_항목이_있으면_규칙_대신_쓴다() {
        List<Spec> ai = List.of(new Spec(ChecklistItemType.DOCUMENT, "신청서", null, true),
                new Spec(ChecklistItemType.DOCUMENT, "재학증명서", "재학생 -> 재학증명서", false));
        List<Spec> items = ChecklistExtractor.extract("온라인 신청", null, "○ 필수\n① 신청서", ai);
        assertThat(items).extracting(Spec::title)
                .containsExactly("자격 조건과 신청 방법 확인", "신청서", "재학증명서", "공식 신청처에서 신청");
        assertThat(items).extracting(Spec::required).containsExactly(true, true, false, true);
    }

    @Test
    void 필수_항목의_해시_키는_required_추가_전_record_문자열과_같다() {
        assertThat(new Spec(ChecklistItemType.DOCUMENT, "신청서", null).hashKey())
                .isEqualTo("Spec[type=DOCUMENT, title=신청서, description=null]");
        assertThat(new Spec(ChecklistItemType.DOCUMENT, "신청서", null, false).hashKey()).endsWith("[optional]");
    }
}
