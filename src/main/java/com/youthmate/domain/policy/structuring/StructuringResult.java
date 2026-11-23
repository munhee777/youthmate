package com.youthmate.domain.policy.structuring;

import com.youthmate.domain.policy.enums.EligibilityAttribute;
import java.util.List;

// AI가 돌려주는 초안. strict 스키마에서 null이 애매해 "없음"도 값(NONE, 0, UNKNOWN)으로 표현한다
public record StructuringResult(List<Condition> conditions, List<Document> documents) {

    public record Condition(
            String excerpt,
            Role role,
            Category category,
            EligibilityAttribute attribute,
            Operator operator,
            long value,
            long valueUpper,
            List<String> valueCodes) {
    }

    public record Document(String title, String excerpt, Requirement required) {
    }

    public enum Role {
        REQUIREMENT, EXCLUSION, PRIORITY, INFO
    }

    public enum Category {
        AGE, EMPLOYMENT, INCOME_ANNUAL, INCOME_MEDIAN, ASSETS, RESIDENCE, HOUSEHOLD, HOUSING, VULNERABLE_GROUP,
        ENROLLMENT, MILITARY, BUSINESS, FARMING, PARTICIPATION_HISTORY, BENEFIT_OVERLAP, ETC
    }

    public enum Operator {
        NONE, EQ, GTE, LTE, BETWEEN, IN
    }

    public enum Requirement {
        REQUIRED, OPTIONAL, UNKNOWN
    }
}
