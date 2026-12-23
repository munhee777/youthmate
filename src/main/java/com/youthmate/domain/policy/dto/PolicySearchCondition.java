package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import java.time.LocalDate;
import java.util.List;

// queryVector·embeddingModel은 AI 검색에서만 쓴다(pgvector 문자열 표현과 그 벡터를 만든 모델)
public record PolicySearchCondition(
        String keyword,
        List<Long> regionMatchIds,
        List<Long> regionExcludeIds,
        List<ApplicationStatus> statuses,
        List<PolicyCategory> categories,
        LocalDate today,
        int size,
        long offset,
        String queryVector,
        String embeddingModel) {

    // LIKE 패턴에 그대로 넣는 단어들
    public List<String> words() {
        return keyword == null || keyword.isBlank() ? List.of() : List.of(escapeLike(keyword.strip()).split("\\s+"));
    }

    // PostgreSQL LIKE의 기본 이스케이프 문자는 백슬래시라, 검색어의 와일드카드를 문자 그대로 찾게 한다
    public static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
