package com.youthmate.domain.policy.structuring;

import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.structuring.StructuringResult.Condition;
import com.youthmate.domain.policy.structuring.StructuringResult.Document;
import com.youthmate.domain.policy.structuring.StructuringResult.Operator;
import com.youthmate.domain.policy.structuring.StructuringResult.Role;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

// AI 초안은 믿지 않는다. 원문 근거가 없으면 버리고, 구조화 값이 틀리면 OTHER(확인 필요)로 내린다
public final class StructuringValidator {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Set<Operator> NUMERIC = Set.of(Operator.EQ, Operator.GTE, Operator.LTE, Operator.BETWEEN);
    private static final Set<String> EMPLOYMENT_CODES = Set.of("EMPLOYED", "JOB_SEEKING", "STUDENT", "SELF_EMPLOYED");
    private static final long MAX_INCOME = 10_000_000_000L;

    public enum Outcome {
        STRUCTURED, OTHER, DOWNGRADED, REJECTED
    }

    public record CheckedCondition(Condition condition, Outcome outcome, String note) {
    }

    public record CheckedDocument(Document document, boolean accepted) {
    }

    public record Validation(List<CheckedCondition> conditions, List<CheckedDocument> documents) {
    }

    private StructuringValidator() {
    }

    public static Validation validate(StructuringInput input, StructuringResult result) {
        String conditionSource = squash(input.conditionText());
        String documentSource = squash(Objects.requireNonNullElse(input.documents(), ""));
        List<CheckedCondition> conditions = Objects.requireNonNullElse(result.conditions(), List.<Condition>of())
                .stream().map(c -> check(c, conditionSource)).toList();
        List<CheckedDocument> documents = Objects.requireNonNullElse(result.documents(), List.<Document>of())
                .stream().map(d -> new CheckedDocument(d, quoted(d.excerpt(), documentSource)
                        && d.title() != null && !d.title().isBlank()))
                .toList();
        return new Validation(conditions, documents);
    }

    private static CheckedCondition check(Condition c, String source) {
        if (!quoted(c.excerpt(), source) || c.role() == null) {
            return new CheckedCondition(c, Outcome.REJECTED, "원문에 없는 문장");
        }
        if (c.attribute() == null || c.attribute() == EligibilityAttribute.OTHER) {
            return new CheckedCondition(asOther(c), Outcome.OTHER, null);
        }
        if (c.role() != Role.REQUIREMENT) {
            return new CheckedCondition(asOther(c), Outcome.DOWNGRADED, "자격 조건이 아니면 구조화하지 않음");
        }
        String problem = structuredProblem(c);
        return problem == null
                ? new CheckedCondition(c, Outcome.STRUCTURED, null)
                : new CheckedCondition(asOther(c), Outcome.DOWNGRADED, problem);
    }

    private static String structuredProblem(Condition c) {
        return switch (c.attribute()) {
            case AGE -> numeric(c, 0, 100);
            case PERSONAL_ANNUAL_INCOME, HOUSEHOLD_ANNUAL_INCOME -> numeric(c, 1, MAX_INCOME);
            case HOUSEHOLD_SIZE -> numeric(c, 1, 20);
            case EMPLOYMENT_STATUS -> c.operator() == Operator.IN && c.valueCodes() != null
                    && !c.valueCodes().isEmpty() && EMPLOYMENT_CODES.containsAll(c.valueCodes())
                    ? null : "취업 상태 코드가 올바르지 않음";
            case EDUCATION_LEVEL, MARITAL_STATUS, GENDER, SPECIAL_TARGET -> "AI 구조화 대상이 아닌 속성";
            case OTHER -> null;
        };
    }

    private static String numeric(Condition c, long min, long max) {
        if (!NUMERIC.contains(c.operator())) {
            return "연산자가 올바르지 않음";
        }
        if (c.value() < min || c.value() > max) {
            return "값이 범위를 벗어남";
        }
        if (c.operator() == Operator.BETWEEN && (c.valueUpper() < c.value() || c.valueUpper() > max)) {
            return "상한이 올바르지 않음";
        }
        return null;
    }

    private static Condition asOther(Condition c) {
        return new Condition(c.excerpt(), c.role(), c.category(), EligibilityAttribute.OTHER, Operator.NONE, 0, 0,
                List.of());
    }

    // 줄바꿈·띄어쓰기 차이만 허용하고 글자는 그대로여야 한다
    static boolean quoted(String excerpt, String source) {
        if (excerpt == null) {
            return false;
        }
        String e = squash(excerpt);
        return !e.isEmpty() && source.contains(e);
    }

    static String squash(String s) {
        return WHITESPACE.matcher(s).replaceAll("");
    }
}
