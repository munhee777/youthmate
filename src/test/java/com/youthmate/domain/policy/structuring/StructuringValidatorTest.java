package com.youthmate.domain.policy.structuring;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.structuring.StructuringResult.Category;
import com.youthmate.domain.policy.structuring.StructuringResult.Condition;
import com.youthmate.domain.policy.structuring.StructuringResult.Document;
import com.youthmate.domain.policy.structuring.StructuringResult.Operator;
import com.youthmate.domain.policy.structuring.StructuringResult.Requirement;
import com.youthmate.domain.policy.structuring.StructuringResult.Role;
import com.youthmate.domain.policy.structuring.StructuringValidator.CheckedCondition;
import com.youthmate.domain.policy.structuring.StructuringValidator.Outcome;
import java.util.List;
import org.junit.jupiter.api.Test;

class StructuringValidatorTest {

    private static final StructuringInput INPUT = new StructuringInput("P1", "청년 지원",
            "1) 만 19세 이상 39세 이하\n2) 서산시민(신청일 기준)", "실업급여 수급자,\n공적연금 수령자", null,
            "1. 주민등록등본\n2. 통장 사본");

    @Test
    void 원문에_없는_문장은_버리고_줄바꿈_띄어쓰기_차이는_허용한다() {
        assertThat(one(condition("서울시민", Role.REQUIREMENT, EligibilityAttribute.OTHER, Operator.NONE, 0, 0))
                .outcome()).isEqualTo(Outcome.REJECTED);
        assertThat(one(condition("실업급여 수급자, 공적연금 수령자", Role.EXCLUSION, EligibilityAttribute.OTHER,
                Operator.NONE, 0, 0)).outcome()).isEqualTo(Outcome.OTHER);
    }

    @Test
    void 올바른_자격_조건만_구조화로_받는다() {
        assertThat(one(condition("만 19세 이상 39세 이하", Role.REQUIREMENT, EligibilityAttribute.AGE,
                Operator.BETWEEN, 19, 39)).outcome()).isEqualTo(Outcome.STRUCTURED);
    }

    @Test
    void 잘못된_구조화와_제외_대상의_구조화는_OTHER로_내린다() {
        CheckedCondition reversed = one(condition("만 19세 이상 39세 이하", Role.REQUIREMENT,
                EligibilityAttribute.AGE, Operator.BETWEEN, 39, 19));
        assertThat(reversed.outcome()).isEqualTo(Outcome.DOWNGRADED);
        assertThat(reversed.condition().attribute()).isEqualTo(EligibilityAttribute.OTHER);
        assertThat(reversed.condition().operator()).isEqualTo(Operator.NONE);

        assertThat(one(condition("만 19세 이상 39세 이하", Role.EXCLUSION, EligibilityAttribute.AGE,
                Operator.BETWEEN, 19, 39)).outcome()).isEqualTo(Outcome.DOWNGRADED);
        assertThat(one(new Condition("서산시민", Role.REQUIREMENT, Category.EMPLOYMENT,
                EligibilityAttribute.EMPLOYMENT_STATUS, Operator.IN, 0, 0, List.of("UNKNOWN"))).outcome())
                .isEqualTo(Outcome.DOWNGRADED);
        // 특화 대상은 AI가 만들 수 없는 속성이라 OTHER로 내린다
        CheckedCondition special = one(new Condition("서산시민", Role.REQUIREMENT, Category.ETC,
                EligibilityAttribute.SPECIAL_TARGET, Operator.IN, 0, 0, List.of("SOLDIER")));
        assertThat(special.outcome()).isEqualTo(Outcome.DOWNGRADED);
        assertThat(special.condition().attribute()).isEqualTo(EligibilityAttribute.OTHER);
    }

    @Test
    void 서류는_제출_서류_원문에_있어야_받는다() {
        var validation = StructuringValidator.validate(INPUT, new StructuringResult(List.of(), List.of(
                new Document("주민등록등본", "주민등록등본", Requirement.REQUIRED),
                new Document("가족관계증명서", "가족관계증명서", Requirement.REQUIRED))));
        assertThat(validation.documents()).extracting(d -> d.accepted()).containsExactly(true, false);
    }

    private static CheckedCondition one(Condition c) {
        return StructuringValidator.validate(INPUT, new StructuringResult(List.of(c), List.of()))
                .conditions().getFirst();
    }

    private static Condition condition(String excerpt, Role role, EligibilityAttribute attribute, Operator op,
            long value, long upper) {
        return new Condition(excerpt, role, Category.ETC, attribute, op, value, upper, List.of());
    }
}
