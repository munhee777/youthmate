package com.youthmate.domain.application.draft;

public interface DraftWriter {

    CommonDraft writeCommon(DraftInput input);

    String writeCustom(DraftInput input, String question, Integer charLimit);

    String model();

    record CommonDraft(String motivation, String introduction, String plan) {
    }
}
