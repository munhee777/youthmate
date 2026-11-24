package com.youthmate.domain.application.enums;

public enum DraftQuestionType {
    MOTIVATION("신청 사유와 지원 동기"),
    INTRODUCTION("자기소개와 현재 상황"),
    PLAN("지원금(혜택) 활용 계획"),
    CUSTOM(null);

    private final String commonQuestion;

    DraftQuestionType(String commonQuestion) {
        this.commonQuestion = commonQuestion;
    }

    public String commonQuestion() {
        return commonQuestion;
    }

    public boolean isCommon() {
        return this != CUSTOM;
    }
}
