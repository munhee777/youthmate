package com.youthmate.domain.policy.collect;

import static com.youthmate.domain.policy.collect.YouthCenterPolicyMapper.codeIn;
import static com.youthmate.domain.policy.collect.YouthCenterPolicyMapper.other;
import static com.youthmate.domain.policy.collect.YouthCenterPolicyMapper.text;

import com.youthmate.domain.policy.collect.PolicySnapshot.RuleCondition;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleGroup;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleNode;
import com.youthmate.domain.policy.entity.EligibilityCondition.Spec;
import com.youthmate.domain.policy.entity.PolicyChecklistItem;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

// 정부24 서비스 한 건(목록·상세·자격 조건) → 정책 스냅샷. 실제 자격은 지원대상 글에 있어 원문은 항상 확인 필요로 남긴다(14.1)
@Component
public class Gov24PolicyMapper {

    public record Service(JsonNode list, JsonNode detail, JsonNode conditions) {
    }

    private static final String YEAR = "(['’]\\d{2}|\\d{4})\\s*(?:[./-]|년)\\s*";
    // 일자까지 있어야 매치한다. "~ 12월", "~ 2027. 2." 같은 글은 날짜로 읽지 않는다
    private static final String MONTH_DAY = "(\\d{1,2})\\s*(?:[./-]|월)\\s*(\\d{1,2})(?!\\d)(?:\\s*[.일])?";
    // 2026. 1. 27. ~ 2026. 12. 31., 2026.8.3.(월) 09:00~ 8.14.(금), 2026년 3월 30일 ~ 5월 29일 같은 표기
    private static final Pattern RANGE = Pattern.compile(
            YEAR + MONTH_DAY + "[^~0-9]*(?:\\d{1,2}(?::\\d{2}|시))?\\s*~[\\s.]*(?:" + YEAR + ")?" + MONTH_DAY);
    // "임산부, 모유수유부"와 "시부모"·"조부모"는 부모를 뜻하지 않는다
    private static final Pattern PARENT = Pattern.compile(
            "(?<!산)부\\s*(?:또는|혹은|나|[·ㆍ,/])\\s*모|모\\s*또는\\s*부|(?<![시조])부모");
    private static final DateTimeFormatter MODIFIED_AT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Set<String> NATIONWIDE_AGENCIES = Set.of("중앙행정기관", "공공기관");
    private static final Set<String> SIDO_AGENCIES = Set.of("광역시도", "교육청");

    // 선별 A(14.1): 대상 연령이 청년 근처로 좁거나 서비스명·지원대상에 "청년"이 있음
    static boolean isYouthTarget(JsonNode list, JsonNode conditions) {
        Integer start = number(conditions.path("JA0110"));
        Integer end = number(conditions.path("JA0111"));
        boolean narrow = start != null && end != null && start >= 14 && end <= 45 && end >= 19;
        return narrow || (list.path("서비스명").asString("") + list.path("지원대상").asString("")).contains("청년");
    }

    /** regionCodesByName: "경기도"·"경기도 고양시" 같은 전체 이름 → 법정동 코드 */
    public PolicySnapshot map(Service s, Map<String, String> regionCodesByName,
                              List<PolicyChecklistItem.Spec> aiDocuments) {
        String id = s.list().path("서비스ID").asString().strip();
        String deadline = field(s, "신청기한");
        Period period = mapPeriod(deadline);
        String method = joinBlocks(
                // 날짜로 읽어도 조기 마감·다음 회차 안내는 원문에만 있어 남긴다
                period.type() != ApplicationPeriodType.ALWAYS_OPEN && deadline != null ? "신청기한: " + deadline : null,
                field(s, "신청방법"),
                Optional.ofNullable(firstNonBlank(str(s.detail(), "접수기관명"), str(s.list(), "접수기관")))
                        .map(t -> "접수기관: " + t).orElse(null));
        String url = cut(str(s.detail(), "온라인신청사이트URL"), 2000);
        Region region = mapRegion(str(s.list(), "소관기관유형"), str(s.list(), "소관기관명"), regionCodesByName);
        PolicyVersion.Content content = new PolicyVersion.Content(
                cut(firstNonBlank(str(s.list(), "서비스명"), "정부24 서비스 " + id), 300),
                firstNonBlank(str(s.detail(), "서비스목적"), str(s.list(), "서비스목적요약")),
                field(s, "지원내용"),
                cut(str(s.list(), "소관기관명"), 200),
                region.scope(),
                period.type(), period.start(), period.end(),
                method, url);
        return new PolicySnapshot(id, str(s.list(), "상세조회URL"), modifiedAt(str(s.list(), "수정일시")),
                content, region.codes(), mapRules(s),
                ChecklistExtractor.extract(method, url, text(str(s.detail(), "구비서류")).orElse(null), aiDocuments),
                Gov24Codes.categories(str(s.list(), "서비스분야")));
    }

    private record Region(RegionScopeType scope, List<String> codes) {
    }

    // 지자체는 소관기관명으로 지역을 찾고, 못 찾거나 지방공기업처럼 지역을 알 수 없으면 좁히지 않는다
    private static Region mapRegion(String type, String agency, Map<String, String> codesByName) {
        if (type != null && NATIONWIDE_AGENCIES.contains(type)) {
            return new Region(RegionScopeType.NATIONWIDE, List.of());
        }
        String name = agency == null ? "" : agency.strip().replaceAll("\\s+", " ");
        String code = null;
        if ("시군구".equals(type)) {
            code = codesByName.get(name);
        } else if (type != null && SIDO_AGENCIES.contains(type)) {
            code = codesByName.entrySet().stream()
                    .filter(e -> !e.getKey().contains(" ") && name.startsWith(e.getKey()))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
        }
        return code == null ? new Region(RegionScopeType.UNSPECIFIED, List.of())
                : new Region(RegionScopeType.INCLUDED_REGIONS, List.of(code));
    }

    record Period(ApplicationPeriodType type, LocalDate start, LocalDate end) {
    }

    static Period mapPeriod(String raw) {
        return mapPeriod(raw, LocalDate.now(SEOUL));
    }

    // 날짜 범위로 읽히지 않는 글("출생일로부터 1년 이내" 등)은 미정으로 두고 원문을 신청 방법에 남긴다.
    // 회차가 여러 개면 오늘 이후에 끝나는 첫 회차, 모두 지났으면 마지막 회차를 기록한다(ERD 14.1 A안)
    static Period mapPeriod(String raw, LocalDate today) {
        if (raw == null) {
            return new Period(ApplicationPeriodType.TO_BE_ANNOUNCED, null, null);
        }
        if (raw.contains("상시")) {
            return new Period(ApplicationPeriodType.ALWAYS_OPEN, null, null);
        }
        Period chosen = null;
        Matcher m = RANGE.matcher(raw);
        while (m.find()) {
            try {
                LocalDate start = date(m.group(1), m.group(2), m.group(3));
                // 끝 연도를 생략하면 시작 연도. 해를 넘기는 범위는 아래 순서 검사에 걸려 건너뛴다
                LocalDate end = date(Objects.requireNonNullElse(m.group(4), m.group(1)), m.group(5), m.group(6));
                if (start.isAfter(end)) {
                    continue;
                }
                chosen = new Period(ApplicationPeriodType.FIXED_PERIOD, start, end);
                if (!end.isBefore(today)) {
                    break;
                }
            } catch (DateTimeException ignored) {
                // 없는 날짜인 범위는 건너뛴다
            }
        }
        return chosen != null ? chosen : new Period(ApplicationPeriodType.TO_BE_ANNOUNCED, null, null);
    }

    private static LocalDate date(String year, String month, String day) {
        // 네 자리 연도 또는 '26 같은 두 자리 연도
        int y = year.length() == 4 ? Integer.parseInt(year) : 2000 + Integer.parseInt(year.substring(1));
        return LocalDate.of(y, Integer.parseInt(month), Integer.parseInt(day));
    }

    private static RuleGroup mapRules(Service s) {
        List<RuleNode> conditions = new ArrayList<>();
        String target = field(s, "지원대상");
        String criteria = field(s, "선정기준");
        age(s.conditions(), str(s.list(), "서비스명") + target).ifPresent(conditions::add);
        target(s.conditions()).ifPresent(conditions::add);
        // 여성으로만 표시됐어도 원문이 "부 또는 모"면 아버지도 대상이다. 자격은 아래 지원대상 원문으로 확인한다
        if (!PARENT.matcher(target + "\n" + criteria).find()) {
            gender(s.conditions()).ifPresent(conditions::add);
        }
        for (Gov24Codes.Group group : Gov24Codes.OTHER_GROUPS) {
            Set<String> codes = group.restricted(s.conditions());
            if (!codes.isEmpty()) {
                conditions.add(other(group.describe(codes)));
            }
        }
        text(target).ifPresent(t -> conditions.add(other("지원대상: " + t)));
        text(criteria).ifPresent(t -> conditions.add(other("선정기준: " + t)));
        return new RuleGroup(LogicalOperator.AND, List.copyOf(conditions));
    }

    // 0세~100세 이상처럼 사실상 제한이 없으면 조건을 만들지 않는다. 만 나이 표기가 없어 경계 1살은 확인 필요로 둔다
    private static Optional<RuleNode> age(JsonNode c, String text) {
        Integer start = number(c.path("JA0110"));
        Integer end = number(c.path("JA0111"));
        if (start == null && end == null) {
            return Optional.empty();
        }
        int min = start == null ? 0 : start;
        int max = end == null ? 999 : end;
        boolean hasMin = min > 0;
        boolean hasMax = max < 100;
        if (!hasMin && !hasMax) {
            return Optional.empty();
        }
        if (min > max) {
            return Optional.of(other("나이: " + min + "~" + max + "세(범위가 올바르지 않음)"));
        }
        Optional<RuleNode> unreliable = YouthCenterPolicyMapper.unreliableAge(min, max, text);
        if (unreliable.isPresent()) {
            return unreliable;
        }
        ComparisonOperator op = hasMin && hasMax ? ComparisonOperator.BETWEEN
                : hasMin ? ComparisonOperator.GTE : ComparisonOperator.LTE;
        String excerpt = op == ComparisonOperator.BETWEEN ? min + "~" + max + "세"
                : op == ComparisonOperator.GTE ? min + "세 이상" : max + "세 이하";
        return Optional.of(new RuleCondition(new Spec(EligibilityAttribute.AGE, op,
                (long) (op == ComparisonOperator.LTE ? max : min), op == ComparisonOperator.BETWEEN ? (long) max : null,
                Set.of(), ReferenceDateRule.EVALUATION_DATE_WITH_MARGIN, "대상 연령 " + excerpt, false)));
    }

    // 남성·여성 중 한쪽만 표시됐을 때만 조건이 된다(둘 다거나 비면 제한 없음)
    private static Optional<RuleNode> gender(JsonNode c) {
        Set<String> codes = Gov24Codes.GENDER.restricted(c);
        if (codes.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(codeIn(EligibilityAttribute.GENDER, Set.of(codes.contains(Gov24Codes.MALE) ? "MALE" : "FEMALE")));
    }

    // 근로자·구직자만 표시됐을 때만 취업 상태로 옮긴다. 다른 특성이 섞이면 "또는/그리고"를 알 수 없어 확인 필요로 둔다
    private static Optional<RuleNode> target(JsonNode c) {
        Set<String> codes = Gov24Codes.TARGET.restricted(c);
        if (codes.isEmpty()) {
            return Optional.empty();
        }
        RuleCondition description = other(Gov24Codes.TARGET.describe(codes));
        if (!Set.of(Gov24Codes.WORKER, Gov24Codes.JOB_SEEKER).containsAll(codes)) {
            return Optional.of(description);
        }
        Set<String> statuses = new TreeSet<>();
        Set<String> uncertain = new TreeSet<>(Set.of("OTHER"));
        if (codes.contains(Gov24Codes.WORKER)) {
            statuses.add("EMPLOYED");
        }
        if (codes.contains(Gov24Codes.JOB_SEEKER)) {
            statuses.add("JOB_SEEKING");
            // 구직 중인 학생도 있어 바로 미충족으로 만들지 않는다
            uncertain.add("STUDENT");
        }
        return Optional.of(new RuleGroup(LogicalOperator.OR, List.of(
                codeIn(EligibilityAttribute.EMPLOYMENT_STATUS, statuses),
                new RuleGroup(LogicalOperator.AND,
                        List.of(codeIn(EligibilityAttribute.EMPLOYMENT_STATUS, uncertain), description)))));
    }

    // 띄어쓰기·괄호·기호 차이를 무시하고 제목을 비교한다
    static String normalize(String title) {
        return title == null ? "" : title.replaceAll("[\\s\\p{Punct}·ㆍ“”‘’「」『』]", "").toLowerCase();
    }

    // 상세 응답이 더 길게 적는 필드는 상세를 먼저 쓴다
    private static String field(Service s, String name) {
        return firstNonBlank(str(s.detail(), name), str(s.list(), name));
    }

    private static String str(JsonNode node, String name) {
        if (node == null) {
            return null;
        }
        String value = node.path(name).asString("").strip();
        return value.isEmpty() ? null : value;
    }

    private static Integer number(JsonNode v) {
        if (v.isNumber()) {
            return v.asInt();
        }
        String digits = v.asString("").replaceAll("[^0-9]", "");
        return digits.isEmpty() ? null : Integer.parseInt(digits);
    }

    private static Instant modifiedAt(String raw) {
        try {
            return raw == null ? null : LocalDateTime.parse(raw, MODIFIED_AT).atZone(SEOUL).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String joinBlocks(String... blocks) {
        String joined = Stream.of(blocks).filter(Objects::nonNull).collect(Collectors.joining("\n\n"));
        return joined.isEmpty() ? null : joined;
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
