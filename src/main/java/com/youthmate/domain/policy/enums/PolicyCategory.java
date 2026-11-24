package com.youthmate.domain.policy.enums;

import java.util.Arrays;
import java.util.List;

public enum PolicyCategory {
    JOB, HOUSING, EDUCATION, WELFARE_CULTURE, PARTICIPATION;

    // 조회 SQL이 string_agg로 이어 붙인 값("HOUSING|JOB")을 선언 순서대로 돌려준다
    public static List<PolicyCategory> parse(String joined) {
        if (joined == null || joined.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(joined.split("\\|")).map(PolicyCategory::valueOf).sorted().toList();
    }
}
