package com.youthmate.domain.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class DraftRequests {

    private DraftRequests() {
    }

    public record Note(@Size(max = 500) String note) {
    }

    public record CustomQuestion(@NotBlank @Size(max = 1000) String question, @Positive @Max(5000) Integer charLimit) {
    }

    public record Answer(@NotNull @Size(max = 5000) String answer) {
    }
}
