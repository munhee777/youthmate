package com.youthmate.domain.application.dto;

import com.youthmate.domain.policy.enums.ChecklistItemType;
import java.time.Instant;

public record ChecklistItemResponse(
        Long id,
        ChecklistItemType itemType,
        String title,
        String description,
        boolean required,
        Instant completedAt) {
}
