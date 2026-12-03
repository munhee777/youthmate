package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.enums.PolicyCategory;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

// 정부24 supportConditions의 JA 플래그("Y"/null). 그룹 안이 전부 Y·전부 빔·해당사항없음이면 제한 없음으로 본다
final class Gov24Codes {

    static final String WORKER = "JA0326";
    static final String JOB_SEEKER = "JA0327";

    record Group(String name, Map<String, String> labels, Set<String> noneCodes) {

        /** 제한이 있으면 Y인 코드, 없으면 빈 집합 */
        Set<String> restricted(JsonNode conditions) {
            Set<String> yes = labels.keySet().stream()
                    .filter(code -> "Y".equals(conditions.path(code).asString("")))
                    .collect(Collectors.toCollection(TreeSet::new));
            boolean everyOption = yes.containsAll(labels.keySet().stream().filter(c -> !noneCodes.contains(c)).toList());
            return yes.isEmpty() || everyOption || yes.stream().anyMatch(noneCodes::contains) ? Set.of() : yes;
        }

        String describe(Set<String> codes) {
            return name + ": " + codes.stream().map(labels::get).collect(Collectors.joining("·"));
        }
    }

    static final Group GENDER = group("성별", Set.of(), "JA0101", "남성", "JA0102", "여성");
    static final Group INCOME = group("기준 중위소득", Set.of(),
            "JA0201", "0~50%", "JA0202", "51~75%", "JA0203", "76~100%", "JA0204", "101~200%", "JA0205", "200% 초과");
    static final Group TARGET = group("대상 특성", Set.of("JA0322"),
            "JA0301", "예비부모/난임", "JA0302", "임산부", "JA0303", "출산/입양",
            "JA0313", "농업인", "JA0314", "어업인", "JA0315", "축산업인", "JA0316", "임업인",
            "JA0317", "초등학생", "JA0318", "중학생", "JA0319", "고등학생", "JA0320", "대학생/대학원생",
            "JA0322", "해당사항없음", WORKER, "근로자/직장인", JOB_SEEKER, "구직자/실업자",
            "JA0328", "장애인", "JA0329", "국가보훈대상자", "JA0330", "질병/질환자");
    static final Group HOUSEHOLD = group("가구 특성", Set.of("JA0410"),
            "JA0401", "다문화가족", "JA0402", "북한이탈주민", "JA0403", "한부모가정/조손가정", "JA0404", "1인가구",
            "JA0410", "해당사항없음", "JA0411", "다자녀가구", "JA0412", "무주택세대", "JA0413", "신규전입",
            "JA0414", "확대가족");
    static final Group BUSINESS_STATUS = group("창업·영업 상태", Set.of(),
            "JA1101", "예비창업자", "JA1102", "영업중", "JA1103", "생계곤란/폐업예정자");
    static final Group BUSINESS_TYPE = group("업종", Set.of(),
            "JA1201", "음식점업", "JA1202", "제조업", "JA1299", "기타업종");
    static final Group ORG_TYPE = group("기관 유형", Set.of(),
            "JA2101", "중소기업", "JA2102", "사회복지시설", "JA2103", "기관/단체");
    static final Group ORG_INDUSTRY = group("기관 업종", Set.of(),
            "JA2201", "제조업", "JA2202", "농업, 임업 및 어업", "JA2203", "정보통신업", "JA2299", "기타업종");

    // 성별은 프로필 속성(GENDER)으로 판정하므로 원문 확인 필요 목록에는 넣지 않는다
    static final String MALE = "JA0101";
    static final String FEMALE = "JA0102";

    static final List<Group> OTHER_GROUPS = List.of(INCOME, HOUSEHOLD, BUSINESS_STATUS, BUSINESS_TYPE,
            ORG_TYPE, ORG_INDUSTRY);

    private static final Map<String, PolicyCategory> CATEGORIES = Map.ofEntries(
            Map.entry("고용·창업", PolicyCategory.JOB), Map.entry("농림축산어업", PolicyCategory.JOB),
            Map.entry("주거·자립", PolicyCategory.HOUSING), Map.entry("보육·교육", PolicyCategory.EDUCATION),
            Map.entry("생활안정", PolicyCategory.WELFARE_CULTURE), Map.entry("보호·돌봄", PolicyCategory.WELFARE_CULTURE),
            Map.entry("보건·의료", PolicyCategory.WELFARE_CULTURE), Map.entry("임신·출산", PolicyCategory.WELFARE_CULTURE),
            Map.entry("문화·환경", PolicyCategory.WELFARE_CULTURE));

    private Gov24Codes() {
    }

    static Set<PolicyCategory> categories(String raw) {
        if (raw == null) {
            return Set.of();
        }
        return Arrays.stream(raw.split("\\|\\|")).map(String::strip)
                .map(CATEGORIES::get).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static Group group(String name, Set<String> noneCodes, String... codeLabels) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (int i = 0; i < codeLabels.length; i += 2) {
            labels.put(codeLabels[i], codeLabels[i + 1]);
        }
        return new Group(name, labels, noneCodes);
    }
}
