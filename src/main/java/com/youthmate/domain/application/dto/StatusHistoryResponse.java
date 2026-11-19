package com.youthmate.domain.application.dto;

import com.youthmate.domain.application.enums.ApplicationProgress;
import java.time.Instant;

public record StatusHistoryResponse(ApplicationProgress previousStatus, ApplicationProgress newStatus,
                                    Instant changedAt) {
}
