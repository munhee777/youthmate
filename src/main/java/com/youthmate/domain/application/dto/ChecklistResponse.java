package com.youthmate.domain.application.dto;

import java.util.List;

public record ChecklistResponse(long completedCount, long totalCount, List<ChecklistItemResponse> items) {

    public static ChecklistResponse of(List<ChecklistItemResponse> items) {
        return new ChecklistResponse(items.stream().filter(i -> i.completedAt() != null).count(), items.size(), items);
    }
}
