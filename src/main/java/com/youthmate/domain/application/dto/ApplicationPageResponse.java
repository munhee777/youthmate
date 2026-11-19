package com.youthmate.domain.application.dto;

import java.util.List;

public record ApplicationPageResponse(List<ApplicationRow> items, int page, int size, long totalCount) {
}
