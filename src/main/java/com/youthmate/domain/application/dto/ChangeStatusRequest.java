package com.youthmate.domain.application.dto;

import com.youthmate.domain.application.enums.ApplicationProgress;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record ChangeStatusRequest(@NotNull ApplicationProgress status, Instant submittedAt) {
}
