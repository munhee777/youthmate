package com.youthmate.domain.policy.collect;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

// 온통청년 코드표(2026-11-19 실제 응답 100건과 교차 검증)
final class YouthCenterCodes {

    static final String APPLY_FIXED_PERIOD = "0057001";
    static final String APPLY_ALWAYS_OPEN = "0057002";
    static final String APPLY_CLOSED = "0057003";

    static final String PROVIDER_LOCAL_GOVERNMENT = "0054002";

    static final String EARN_ANY = "0043001";
    static final String EARN_ANNUAL = "0043002";

    static final String JOB_EMPLOYED = "0013001";
    static final String JOB_SELF_EMPLOYED = "0013002";
    static final String JOB_UNEMPLOYED = "0013003";

    static final Group JOB = new Group("취업 상태", "0013010", Map.of(
            "0013001", "재직자", "0013002", "자영업자", "0013003", "미취업자", "0013004", "프리랜서",
            "0013005", "일용근로자", "0013006", "(예비)창업자", "0013007", "단기근로자", "0013008", "영농종사자",
            "0013009", "기타"));
    static final Group SCHOOL = new Group("학력", "0049010", Map.of(
            "0049001", "고졸 미만", "0049002", "고교 재학", "0049003", "고졸 예정", "0049004", "고교 졸업",
            "0049005", "대학 재학", "0049006", "대졸 예정", "0049007", "대학 졸업", "0049008", "석·박사",
            "0049009", "기타"));
    static final Group MARRIAGE = new Group("혼인", "0055003", Map.of("0055001", "기혼", "0055002", "미혼"));
    static final Group MAJOR = new Group("전공", "0011009", Map.of(
            "0011001", "인문계열", "0011002", "사회계열", "0011003", "상경계열", "0011004", "이학계열",
            "0011005", "공학계열", "0011006", "예체능계열", "0011007", "농산업계열", "0011008", "기타"));
    static final Group SPECIAL = new Group("특화 대상", "0014010", Map.of(
            "0014001", "중소기업", "0014002", "여성", "0014003", "기초생활수급자", "0014004", "한부모가정",
            "0014005", "장애인", "0014006", "농업인", "0014007", "군인", "0014008", "지역인재", "0014009", "기타"));

    private YouthCenterCodes() {
    }

    record Group(String label, String unrestricted, Map<String, String> names) {

        // 제한없음이거나 선택지를 전부 고른 경우는 제한이 없는 것으로 본다
        boolean isUnrestricted(Set<String> codes) {
            return codes.isEmpty() || codes.contains(unrestricted) || codes.containsAll(names.keySet());
        }

        String describe(Set<String> codes) {
            return label + ": " + new TreeSet<>(codes).stream()
                    .map(code -> names.getOrDefault(code, code))
                    .collect(Collectors.joining(", "));
        }
    }
}
