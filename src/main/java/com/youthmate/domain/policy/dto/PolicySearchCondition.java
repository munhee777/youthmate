package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import java.time.LocalDate;
import java.util.List;

public record PolicySearchCondition(
        String keyword,
        List<Long> regionMatchIds,
        List<Long> regionExcludeIds,
        List<ApplicationStatus> statuses,
        LocalDate today,
        int size,
        long offset) {
}
