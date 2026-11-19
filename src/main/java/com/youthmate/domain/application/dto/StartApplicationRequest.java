package com.youthmate.domain.application.dto;

import jakarta.validation.constraints.NotNull;

public record StartApplicationRequest(@NotNull Long policyId) {
}
