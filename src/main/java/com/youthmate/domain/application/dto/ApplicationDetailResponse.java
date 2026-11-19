package com.youthmate.domain.application.dto;

import java.util.List;

public record ApplicationDetailResponse(ApplicationRow application, List<StatusHistoryResponse> history) {
}
