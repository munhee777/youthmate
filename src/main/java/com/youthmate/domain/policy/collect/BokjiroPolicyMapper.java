package com.youthmate.domain.policy.collect;

import static com.youthmate.domain.policy.collect.YouthCenterPolicyMapper.other;
import static com.youthmate.domain.policy.collect.YouthCenterPolicyMapper.text;

import com.youthmate.domain.policy.collect.BokjiroClient.Kind;
import com.youthmate.domain.policy.collect.BokjiroXml.Entry;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleGroup;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleNode;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.enums.RegionScopeType;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

// 복지로 서비스 한 건(목록·상세) → 정책 스냅샷. 신청기한과 나이 같은 숫자 조건이 없어 지원대상·선정기준 원문은 항상 확인 필요로 남긴다
@Component
public class BokjiroPolicyMapper {

    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final String NO_END = "99991231";

    /** regionCodesByName: "경기도"·"경기도 고양시" 같은 전체 이름 → 법정동 코드 */
    public PolicySnapshot map(Kind kind, Entry list, Entry detail, Map<String, String> regionCodesByName) {
        boolean central = kind == Kind.CENTRAL;
        String id = list.get("servId");
        String agency = central ? detail.get("jurMnofNm") : firstNonBlank(detail.get("bizChrDeptNm"), list.get("bizChrDeptNm"));
        String description = central ? detail.get("wlfareInfoOutlCn") : detail.get("servDgst");
        String target = text(central ? detail.get("tgtrDtlCn") : detail.get("sprtTrgtCn")).orElse(null);
        String criteria = text(detail.get("slctCritCn")).orElse(null);
        String method = central ? centralMethod(detail) : localMethod(detail);
        Region region = central ? new Region(RegionScopeType.NATIONWIDE, List.of())
                : mapRegion(detail.get("ctpvNm"), detail.get("sggNm"), regionCodesByName);

        PolicyVersion.Content content = new PolicyVersion.Content(
                cut(firstNonBlank(detail.get("servNm"), list.get("servNm"), "복지로 서비스 " + id), 300),
                description, text(detail.get("alwServCn")).orElse(null), cut(agency, 200), region.scope(),
                ApplicationPeriodType.TO_BE_ANNOUNCED, null, null, method, null);
        return new PolicySnapshot(id, sourceUrl(kind, id, list.get("servDtlLink")), modifiedAt(detail.get("lastModYmd")),
                content, region.codes(), rules(target, criteria), ChecklistExtractor.extract(method, null, null),
                categories(central ? list.get("intrsThemaArray") : list.get("intrsThemaNmArray")));
    }

    // 출처 주소는 필수라 목록에 링크가 없으면 서비스ID로 복지로 상세 주소를 만든다(중앙 01, 지자체 02)
    private static String sourceUrl(Kind kind, String id, String link) {
        return link != null ? cut(link, 2000)
                : "https://www.bokjiro.go.kr/ssis-tbu/twataa/wlfareInfo/moveTWAT52011M.do?wlfareInfoId=" + id
                        + "&wlfareInfoReldBztpCd=" + (kind == Kind.CENTRAL ? "01" : "02");
    }

    // 조건이 하나도 없으면 판정 엔진이 "자격 조건 없음"으로 보므로, 비어 있어도 확인 필요 조건을 하나 둔다
    private static RuleGroup rules(String target, String criteria) {
        List<RuleNode> conditions = new ArrayList<>();
        if (target != null) {
            conditions.add(other("지원대상: " + target));
        }
        // 선정기준이 "지원대상을 참고하라"는 한 줄이면 같은 조건을 반복하지 않는다
        if (criteria != null && !criteria.startsWith("지원대상의 내용을 참고")) {
            conditions.add(other("선정기준: " + criteria));
        }
        if (conditions.isEmpty()) {
            conditions.add(other("지원대상: 복지로에 자세한 조건이 없어 공고 확인이 필요합니다"));
        }
        return new RuleGroup(LogicalOperator.AND, List.copyOf(conditions));
    }

    private static String centralMethod(Entry detail) {
        String steps = detail.list("applmetList").stream().map(e -> e.get("servSeDetailLink")).filter(Objects::nonNull)
                .distinct().collect(Collectors.joining("\n"));
        return joinBlocks(steps.isEmpty() ? null : "신청 절차\n" + steps, inquiry(detail));
    }

    private static String localMethod(Entry detail) {
        String route = detail.get("aplyMtdNm");
        return joinBlocks(text(detail.get("aplyMtdCn")).orElse(null), route == null ? null : "신청 경로: " + route,
                period(detail.get("enfcBgngYmd"), detail.get("enfcEndYmd")), inquiry(detail));
    }

    // 신청기한 필드가 없어 시행 기간만 안내한다. 시행 기간은 신청 기간이 아니므로 모집 상태에는 쓰지 않는다
    private static String period(String from, String to) {
        LocalDate start = date(from);
        if (start == null) {
            return null;
        }
        return "시행 기간: " + start + " ~ " + (to == null || NO_END.equals(to) || date(to) == null ? "종료일 미정" : date(to));
    }

    private static String inquiry(Entry detail) {
        String lines = detail.list("inqplCtadrList").stream()
                .map(e -> joinWords(firstNonBlank(e.get("servSeDetailNm"), e.get("wlfareInfoReldNm")),
                        firstNonBlank(e.get("servSeDetailLink"), e.get("wlfareInfoReldCn"))))
                .filter(Objects::nonNull).distinct().collect(Collectors.joining("\n"));
        return lines.isEmpty() ? null : "문의\n" + lines;
    }

    record Region(RegionScopeType scope, List<String> codes) {
    }

    // 일반구처럼 목록에 없는 이름은 상위 시로 넓히고, 끝내 못 찾으면 좁히지 않고 확인 필요로 둔다
    static Region mapRegion(String ctpv, String sgg, Map<String, String> codesByName) {
        if (ctpv == null || ctpv.isBlank()) {
            return new Region(RegionScopeType.UNSPECIFIED, List.of());
        }
        List<String> words = Stream.of(ctpv, sgg == null ? "" : sgg).flatMap(s -> Arrays.stream(s.strip().split("\\s+")))
                .filter(w -> !w.isEmpty()).collect(Collectors.toCollection(ArrayList::new));
        while (!words.isEmpty()) {
            String code = codesByName.get(String.join(" ", words));
            if (code != null) {
                return new Region(RegionScopeType.INCLUDED_REGIONS, List.of(code));
            }
            words.removeLast();
        }
        return new Region(RegionScopeType.UNSPECIFIED, List.of());
    }

    // 주거·일자리·교육만 따로 두고 나머지 복지 주제는 복지·문화로 묶는다
    static Set<PolicyCategory> categories(String themes) {
        if (themes == null || themes.isBlank()) {
            return Set.of(PolicyCategory.WELFARE_CULTURE);
        }
        Set<PolicyCategory> result = new LinkedHashSet<>();
        for (String theme : themes.split(",")) {
            result.add(switch (theme.strip()) {
                case "주거" -> PolicyCategory.HOUSING;
                case "일자리" -> PolicyCategory.JOB;
                case "교육" -> PolicyCategory.EDUCATION;
                default -> PolicyCategory.WELFARE_CULTURE;
            });
        }
        return result;
    }

    private static Instant modifiedAt(String raw) {
        LocalDate date = date(raw);
        return date == null ? null : date.atStartOfDay(SEOUL).toInstant();
    }

    private static LocalDate date(String raw) {
        try {
            return raw == null ? null : LocalDate.parse(raw, YMD);
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static String joinWords(String a, String b) {
        String joined = Stream.of(a, b).filter(Objects::nonNull).collect(Collectors.joining(" "));
        return joined.isEmpty() ? null : joined;
    }

    private static String joinBlocks(String... blocks) {
        String joined = Stream.of(blocks).filter(Objects::nonNull).collect(Collectors.joining("\n\n"));
        return joined.isEmpty() ? null : joined;
    }

    private static String firstNonBlank(String... values) {
        return Stream.of(values).filter(v -> v != null && !v.isBlank()).findFirst().orElse(null);
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
