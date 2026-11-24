package com.youthmate.domain.application.dto;

import com.youthmate.domain.application.entity.ApplicationDraft;
import com.youthmate.domain.application.enums.DraftQuestionType;
import java.time.Instant;

public record DraftItemResponse(
        long id, DraftQuestionType questionType, String question, Integer charLimit, String aiDraft, String answer,
        String model, Instant generatedAt) {

    public static DraftItemResponse from(ApplicationDraft d) {
        return new DraftItemResponse(d.getId(), d.getQuestionType(), d.getQuestion(), d.getCharLimit(), d.getAiDraft(),
                d.getAnswer(), d.getModel(), d.getGeneratedAt());
    }
}
