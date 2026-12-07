package com.youthmate.domain.application.dto;

import com.youthmate.domain.application.draft.DraftInput;
import java.util.List;

// aiInput은 생성할 때 OpenAI로 보내는 신청자 정보 그대로다(메모는 note로 따로 보냄)
public record DraftResponse(
        String note, boolean editable, long remainingToday, boolean profileMissing, boolean aiConsent, List<DraftInput.Field> aiInput,
        List<DraftItemResponse> items) {
}
