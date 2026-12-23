package com.youthmate.domain.policy.collect;

import static com.youthmate.domain.policy.collect.YouthCenterCodes.JOB;
import static com.youthmate.domain.policy.collect.YouthCenterCodes.JOB_EMPLOYED;
import static com.youthmate.domain.policy.collect.YouthCenterCodes.JOB_SELF_EMPLOYED;
import static com.youthmate.domain.policy.collect.YouthCenterCodes.JOB_UNEMPLOYED;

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
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

// 온통청년 응답 한 건 → 정책 스냅샷. 애매하면 좁히지 않고 OTHER(확인 필요)로 넓힌다
@Component
public class YouthCenterPolicyMapper {

    static final String DETAIL_URL = "https://www.youthcenter.go.kr/youthPolicy/ythPlcyTotalSearch/ythPlcyDetail/";

    private static final Pattern CARE_LEAVER = Pattern.compile("자립준비|자립정착금|보호종료|보호연장|퇴소");
    private static final Pattern PERIOD = Pattern.compile("(\\d{8})\\s*~\\s*(\\d{8})");
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter MODIFIED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Set<String> EMPTY_TEXTS = Set.of("", "-", "없음", "해당없음", "해당 없음", "해당사항 없음", "해당사항없음",
            "제한없음", "제한 없음");

    public PolicySnapshot map(YouthCenterPolicy p, Set<String> knownRegionCodes) {
        return map(p, knownRegionCodes, null);
    }

    public PolicySnapshot map(YouthCenterPolicy p, Set<String> knownRegionCodes,
                              List<PolicyChecklistItem.Spec> aiDocuments) {
        return map(p, knownRegionCodes, aiDocuments, LocalDate.now(SEOUL));
    }

    PolicySnapshot map(YouthCenterPolicy p, Set<String> knownRegionCodes,
                       List<PolicyChecklistItem.Spec> aiDocuments, LocalDate today) {
        Region region = mapRegion(zipCodes(p), p.pvsnInstGroupCd(), knownRegionCodes);
        Period period = mapPeriod(p.aplyPrdSeCd(), p.aplyYmd(), p.bizPrdEndYmd(), today);
        PolicyVersion.Content content = new PolicyVersion.Content(
                cut(firstNonBlank(p.plcyNm(), "청년정책 " + p.plcyNo()), 300),
                clean(p.plcyExplnCn()),
                clean(p.plcySprtCn()),
                cut(firstNonBlank(p.sprvsnInstCdNm(), p.operInstCdNm()), 200),
                region.scope(),
                period.type(), period.start(), period.end(),
                clean(p.plcyAplyMthdCn()),
                cut(clean(p.aplyUrlAddr()), 2000));
        return new PolicySnapshot(p.plcyNo().trim(), DETAIL_URL + p.plcyNo().trim(), modifiedAt(p.lastMdfcnDt()),
                content, region.codes(), mapRules(p),
                ChecklistExtractor.extract(content.applicationMethod(), content.applicationUrl(),
                        text(p.sbmsnDcmntCn()).orElse(null), aiDocuments),
                YouthCenterCodes.categories(p.lclsfNm()));
    }

    private record Region(RegionScopeType scope, List<String> codes) {
    }

    private static final int LOCAL_NEAR_NATIONWIDE = 200;

    // 2026-07 인천 개편: 옛 구역을 모두 덮도록 새 구를 대상으로 넓힌다. 온통청년은 옛 중구·동구를 제물포구(28125)로,
    // 옛 서구를 검단구(28290)로만 옮겨 적어 영종구(28155)·서해구(28275)가 빠지므로 함께 넣는다
    private static final Map<String, List<String>> INCHEON_REORG = Map.of(
            "28110", List.of("28125", "28155"),
            "28140", List.of("28125"),
            "28260", List.of("28275", "28290"),
            "28125", List.of("28125", "28155"),
            "28290", List.of("28275", "28290"));

    // 온통청년은 서산시 기관(453...)이 올린 정책에도 태안군 코드를 준다(태안군 기관은 462...)
    private static String zipCodes(YouthCenterPolicy p) {
        return "44825".equals(trim(p.zipCd())) && trim(p.sprvsnInstCd()).startsWith("453") ? "44210" : p.zipCd();
    }

    // 시도 코드(예: 30000)는 시도로, 일반구는 끝자리를 0으로 바꾼 상위 시로 맞춘다. 끝내 못 맞추면 지역을 좁히지 않는다
    private Region mapRegion(String zipCd, String providerGroup, Set<String> known) {
        Set<String> codes = split(zipCd);
        // 지자체 사업이 사실상 전국을 나열하면 거주 요건이 본문에만 있을 수 있어 충족으로 확정하지 않는다
        if (YouthCenterCodes.PROVIDER_LOCAL_GOVERNMENT.equals(trim(providerGroup))
                && codes.size() >= LOCAL_NEAR_NATIONWIDE) {
            return new Region(RegionScopeType.UNSPECIFIED, List.of());
        }
        Set<String> resolved = new TreeSet<>();
        boolean unmatched = false;
        for (String code : codes) {
            List<String> candidates = INCHEON_REORG.getOrDefault(code, List.of(code));
            for (String candidate : candidates) {
                String exact = candidate + "00000";
                String parentCity = candidate.substring(0, candidate.length() - 1) + "0" + "00000";
                if (known.contains(exact)) {
                    resolved.add(exact);
                } else if (candidate.length() == 5 && known.contains(parentCity)) {
                    resolved.add(parentCity);
                } else {
                    unmatched = true;
                }
            }
        }
        if (resolved.isEmpty() || unmatched) {
            return new Region(RegionScopeType.UNSPECIFIED, List.of());
        }
        if (resolved.containsAll(known.stream().filter(c -> !c.endsWith("00000000")).toList())) {
            return new Region(RegionScopeType.NATIONWIDE, List.of());
        }
        return new Region(RegionScopeType.INCLUDED_REGIONS, List.copyOf(resolved));
    }

    private record Period(ApplicationPeriodType type, LocalDate start, LocalDate end) {
    }

    // 상시 모집이어도 사업이 끝났으면 신청할 수 없다. 다만 12월 31일은 해마다 이어지는 사업의 한 해 끝인 경우가 많아
    // 다음 해 동안은 기간 미정으로 두고, 그 뒤에도 종료일이 그대로면 마감으로 본다
    private static ApplicationPeriodType alwaysOpenType(String businessEnd, LocalDate today) {
        LocalDate end;
        try {
            end = LocalDate.parse(trim(businessEnd), YMD);
        } catch (DateTimeParseException e) {
            return ApplicationPeriodType.ALWAYS_OPEN;
        }
        if (!end.isBefore(today)) {
            return ApplicationPeriodType.ALWAYS_OPEN;
        }
        return end.equals(LocalDate.of(today.getYear() - 1, 12, 31))
                ? ApplicationPeriodType.TO_BE_ANNOUNCED : ApplicationPeriodType.CLOSED;
    }

    private Period mapPeriod(String code, String ymd, String businessEnd, LocalDate today) {
        String c = trim(code);
        if (YouthCenterCodes.APPLY_ALWAYS_OPEN.equals(c)) {
            return new Period(alwaysOpenType(businessEnd, today), null, null);
        }
        if (YouthCenterCodes.APPLY_CLOSED.equals(c)) {
            return new Period(ApplicationPeriodType.CLOSED, null, null);
        }
        if (YouthCenterCodes.APPLY_FIXED_PERIOD.equals(c)) {
            Matcher m = PERIOD.matcher(trim(ymd));
            if (m.find()) {
                try {
                    LocalDate start = LocalDate.parse(m.group(1), YMD);
                    LocalDate end = LocalDate.parse(m.group(2), YMD);
                    if (!start.isAfter(end)) {
                        return new Period(ApplicationPeriodType.FIXED_PERIOD, start, end);
                    }
                } catch (DateTimeParseException ignored) {
                    // 날짜를 읽지 못하면 아래의 미정으로 처리
                }
            }
        }
        return new Period(ApplicationPeriodType.TO_BE_ANNOUNCED, null, null);
    }

    private RuleGroup mapRules(YouthCenterPolicy p) {
        List<RuleNode> conditions = new ArrayList<>();
        age(p).ifPresent(conditions::add);
        employment(split(p.jobCd())).ifPresent(conditions::add);
        income(p).ifPresent(conditions::add);
        education(split(p.schoolCd())).ifPresent(conditions::add);
        marriage(split(p.mrgSttsCd())).ifPresent(conditions::add);
        Set<String> majors = split(p.plcyMajorCd());
        if (!YouthCenterCodes.MAJOR.isUnrestricted(majors)) {
            conditions.add(other(YouthCenterCodes.MAJOR.describe(majors)));
        }
        special(split(p.sbizCd())).ifPresent(conditions::add);
        text(p.addAplyQlfcCndCn()).ifPresent(t -> conditions.add(other("추가 자격: " + t)));
        text(p.ptcpPrpTrgtCn()).ifPresent(t -> conditions.add(other("참여 제외 대상: " + t)));
        return new RuleGroup(LogicalOperator.AND, List.copyOf(conditions));
    }

    private Optional<RuleNode> age(YouthCenterPolicy p) {
        long min = number(p.sprtTrgtMinAge());
        long max = number(p.sprtTrgtMaxAge());
        if (min <= 0 && max <= 0) {
            return Optional.empty();
        }
        if (min > 0 && max > 0 && min > max) {
            return Optional.of(other("나이: 만 " + min + "~" + max + "세(범위가 올바르지 않음)"));
        }
        Optional<RuleNode> unreliable = unreliableAge(min, max, p.plcyNm() + p.plcySprtCn());
        if (unreliable.isPresent()) {
            return unreliable;
        }
        ComparisonOperator op = min > 0 && max > 0 ? ComparisonOperator.BETWEEN
                : min > 0 ? ComparisonOperator.GTE : ComparisonOperator.LTE;
        Long value = op == ComparisonOperator.LTE ? max : min;
        Long upper = op == ComparisonOperator.BETWEEN ? max : null;
        String excerpt = op == ComparisonOperator.BETWEEN ? "만 " + min + "~" + max + "세"
                : op == ComparisonOperator.GTE ? "만 " + min + "세 이상" : "만 " + max + "세 이하";
        return Optional.of(new RuleCondition(new Spec(EligibilityAttribute.AGE, op, value, upper, Set.of(),
                ReferenceDateRule.EVALUATION_DATE_WITH_MARGIN, excerpt, false)));
    }

    // 신청자의 나이로 볼 수 없는 값은 미충족으로 확정하지 않고 확인 필요로 둔다
    static Optional<RuleNode> unreliableAge(long min, long max, String text) {
        String reason = null;
        if (min < 10 && max > 0 && max <= 18) {
            reason = "자녀 나이일 수 있음";
        } else if (max > 0 && max <= 20 && CARE_LEAVER.matcher(text).find()) {
            reason = "보호종료 당시 나이일 수 있음";
        } else if (min == 34 && max == 99) {
            // 인천 정책에 반복되는 값. 원문은 대부분 19~39세다
            reason = "원문과 다를 수 있음";
        }
        return Optional.ofNullable(reason)
                .map(r -> other("나이: " + (min > 0 ? "만 " + min + "~" : "만 ") + max + (min > 0 ? "세" : "세 이하") + "(" + r + ")"));
    }

    // 재직·자영업·미취업과, 대표 상태와 겹칠 수 있는 프리랜서·일용·단기근로·창업·영농은 프로필 값으로 옮긴다
    // (추가 항목은 사용자가 답해야 판정되고, 답하지 않았으면 엔진이 확인 필요로 둔다). 프로필 OTHER와 "기타"는 뜻을 몰라 확인 필요로 둔다
    private Optional<RuleNode> employment(Set<String> codes) {
        if (JOB.isUnrestricted(codes)) {
            return Optional.empty();
        }
        Set<String> statuses = new TreeSet<>();
        if (codes.contains(JOB_EMPLOYED)) {
            statuses.add("EMPLOYED");
        }
        if (codes.contains(JOB_SELF_EMPLOYED)) {
            statuses.add("SELF_EMPLOYED");
        }
        if (codes.contains(JOB_UNEMPLOYED)) {
            statuses.add("JOB_SEEKING");
            statuses.add("STUDENT");
        }
        codes.stream().map(YouthCenterCodes.JOB_EXTRA_TO_PROFILE::get).filter(Objects::nonNull).forEach(statuses::add);
        RuleCondition description = other(JOB.describe(codes));
        boolean unmappable = codes.stream().anyMatch(c -> !YouthCenterCodes.JOB_EXTRA_TO_PROFILE.containsKey(c)
                && !Set.of(JOB_EMPLOYED, JOB_SELF_EMPLOYED, JOB_UNEMPLOYED).contains(c));
        if (statuses.isEmpty()) {
            return Optional.of(description);
        }
        RuleCondition mapped = codeIn(EligibilityAttribute.EMPLOYMENT_STATUS, statuses);
        // "기타" 등 뜻을 알 수 없는 코드가 있으면 누구도 미충족으로 확정하지 않는다
        RuleNode fallback = unmappable
                ? description
                : new RuleGroup(LogicalOperator.AND,
                        List.of(codeIn(EligibilityAttribute.EMPLOYMENT_STATUS, Set.of("OTHER")), description));
        return Optional.of(new RuleGroup(LogicalOperator.OR, List.of(mapped, fallback)));
    }

    private Optional<RuleNode> education(Set<String> codes) {
        if (YouthCenterCodes.SCHOOL.isUnrestricted(codes)) {
            return Optional.empty();
        }
        Set<String> uncertain = new TreeSet<>(Set.of("OTHER"));
        // 석·박사도 대학을 졸업했으므로 대졸 대상에서 바로 미충족으로 만들지 않는다
        if (codes.contains("0049007")) {
            uncertain.add("GRADUATE_SCHOOL");
        }
        // 졸업 예정자는 아직 재학생이라 재학 대상에서 바로 미충족으로 만들지 않는다
        if (codes.contains("0049005")) {
            uncertain.add("UNIVERSITY_GRADUATING");
        }
        if (codes.contains("0049002")) {
            uncertain.add("HIGH_SCHOOL_GRADUATING");
        }
        return Optional.of(codeRule(EligibilityAttribute.EDUCATION_LEVEL, codes, YouthCenterCodes.SCHOOL_TO_PROFILE,
                YouthCenterCodes.SCHOOL_OTHER, uncertain, YouthCenterCodes.SCHOOL.describe(codes)));
    }

    private Optional<RuleNode> marriage(Set<String> codes) {
        if (YouthCenterCodes.MARRIAGE.isUnrestricted(codes)) {
            return Optional.empty();
        }
        return Optional.of(codeRule(EligibilityAttribute.MARITAL_STATUS, codes, YouthCenterCodes.MARRIAGE_TO_PROFILE,
                null, Set.of("OTHER"), YouthCenterCodes.MARRIAGE.describe(codes)));
    }

    // 옮길 수 없는 코드가 섞이면 좁히지 않는다. 애매한 프로필 값(uncertain)은 확인 필요로 보낸다.
    // "기타"(otherCode)가 섞이면 취업 상태처럼 누구도 미충족으로 확정하지 않는다
    private static RuleNode codeRule(EligibilityAttribute attribute, Set<String> codes, Map<String, String> toProfile,
                                     String otherCode, Set<String> uncertain, String description) {
        RuleCondition other = other(description);
        boolean untranslatable = codes.stream()
                .anyMatch(c -> !toProfile.containsKey(c) && !c.equals(otherCode));
        Set<String> allowed = codes.stream().filter(toProfile::containsKey).map(toProfile::get)
                .collect(Collectors.toCollection(TreeSet::new));
        if (allowed.isEmpty() || untranslatable) {
            return other;
        }
        if (otherCode != null && codes.contains(otherCode)) {
            return new RuleGroup(LogicalOperator.OR, List.of(codeIn(attribute, allowed), other));
        }
        Set<String> maybe = new TreeSet<>(uncertain);
        maybe.removeAll(allowed);
        return new RuleGroup(LogicalOperator.OR, List.of(codeIn(attribute, allowed),
                new RuleGroup(LogicalOperator.AND, List.of(codeIn(attribute, maybe), other))));
    }

    // 코드 목록은 "이 중 하나"라 옮긴 조건 하나만 맞아도 충족한다. 맞지 않거나 답하지 않았으면 원문 확인 필요로 둔다
    // (원문의 중소기업이 채용·지원 대상 기업을 뜻하는 경우가 많아 해당하지 않아도 미충족으로 확정하지 않는다)
    private Optional<RuleNode> special(Set<String> codes) {
        if (YouthCenterCodes.SPECIAL.isUnrestricted(codes)) {
            return Optional.empty();
        }
        List<RuleNode> mapped = new ArrayList<>();
        if (codes.contains(YouthCenterCodes.SPECIAL_WOMEN)) {
            mapped.add(codeIn(EligibilityAttribute.GENDER, Set.of("FEMALE")));
        }
        if (codes.contains(YouthCenterCodes.SPECIAL_FARMER)) {
            mapped.add(codeIn(EligibilityAttribute.EMPLOYMENT_STATUS, Set.of("FARMER")));
        }
        Set<String> targets = codes.stream().map(YouthCenterCodes.SPECIAL_TO_PROFILE::get).filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        if (!targets.isEmpty()) {
            mapped.add(codeIn(EligibilityAttribute.SPECIAL_TARGET, targets));
        }
        RuleCondition description = other(YouthCenterCodes.SPECIAL.describe(codes));
        if (mapped.isEmpty()) {
            return Optional.of(description);
        }
        mapped.add(description);
        return Optional.of(new RuleGroup(LogicalOperator.OR, List.copyOf(mapped)));
    }

    private Optional<RuleNode> income(YouthCenterPolicy p) {
        String code = trim(p.earnCndSeCd());
        if (code.isEmpty() || YouthCenterCodes.EARN_ANY.equals(code)) {
            return Optional.empty();
        }
        if (YouthCenterCodes.EARN_ANNUAL.equals(code)) {
            long min = number(p.earnMinAmt());
            long max = number(p.earnMaxAmt());
            String excerpt = "연소득 " + (min > 0 ? min + "만원 이상 " : "") + (max > 0 ? max + "만원 이하" : "")
                    + " (개인·가구 기준 미표기)";
            if (max <= 0 || min > max) {
                return Optional.of(other(excerpt.trim()));
            }
            ComparisonOperator op = min > 0 ? ComparisonOperator.BETWEEN : ComparisonOperator.LTE;
            RuleCondition personal = new RuleCondition(new Spec(EligibilityAttribute.PERSONAL_ANNUAL_INCOME, op,
                    min > 0 ? min * 10_000 : max * 10_000, min > 0 ? max * 10_000 : null, Set.of(), null,
                    excerpt, false));
            return Optional.of(new RuleGroup(LogicalOperator.OR, List.of(personal, other(excerpt))));
        }
        return Optional.of(other(text(p.earnEtcCn()).map(t -> "소득: " + t)
                .orElse("소득 조건 있음(세부 내용은 공식 공고 확인)")));
    }

    static RuleCondition codeIn(EligibilityAttribute attribute, Set<String> codes) {
        return new RuleCondition(new Spec(attribute, ComparisonOperator.IN, null, null,
                new TreeSet<>(codes), null, null, false));
    }

    static RuleCondition other(String excerpt) {
        return new RuleCondition(new Spec(EligibilityAttribute.OTHER, null, null, null, Set.of(), null, excerpt, true));
    }

    public static Optional<String> text(String raw) {
        String t = trim(raw);
        return EMPTY_TEXTS.contains(t) ? Optional.empty() : Optional.of(t);
    }

    private static Set<String> split(String raw) {
        return Arrays.stream(trim(raw).split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static long number(String raw) {
        try {
            return Long.parseLong(trim(raw));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Instant modifiedAt(String raw) {
        try {
            return LocalDateTime.parse(trim(raw), MODIFIED_AT).atZone(SEOUL).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String clean(String raw) {
        String t = trim(raw);
        return t.isEmpty() ? null : t;
    }

    private static String firstNonBlank(String a, String b) {
        String first = clean(a);
        return first != null ? first : clean(b);
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static String trim(String raw) {
        return raw == null ? "" : raw.strip();
    }
}
