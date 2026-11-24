package com.youthmate.domain.policy.dto;

import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import java.time.LocalDate;
import java.util.List;

public record PolicySearchCondition(
        String keyword,
        List<Long> regionMatchIds,
        List<Long> regionExcludeIds,
        List<ApplicationStatus> statuses,
        List<PolicyCategory> categories,
        LocalDate today,
        int size,
        long offset) {
}
