package com.youthmate.domain.eligibility.dto;

import com.youthmate.domain.eligibility.enums.ConditionAnswer;
import jakarta.validation.constraints.NotNull;

public record ConditionAnswerRequest(@NotNull ConditionAnswer answer) {
}
