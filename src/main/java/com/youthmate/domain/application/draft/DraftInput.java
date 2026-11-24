package com.youthmate.domain.application.draft;

import java.util.List;

// OpenAI에 보내는 내용 전체. applicant는 화면의 "AI에 보내는 정보"에도 그대로 보여 준다
public record DraftInput(PolicyPart policy, List<Field> applicant, String note) {

    private static final int MAX_POLICY_TEXT = 2000;

    public record PolicyPart(String title, String agencyName, String description, String supportContent,
                             String applicationMethod) {
    }

    public record Field(String label, String value) {
    }

    String toPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("[정책]\n");
        line(sb, "정책명", policy.title());
        line(sb, "담당 기관", policy.agencyName());
        line(sb, "정책 소개", cut(policy.description()));
        line(sb, "지원 내용", cut(policy.supportContent()));
        line(sb, "신청 방법", cut(policy.applicationMethod()));
        sb.append("\n[신청자 정보]\n");
        applicant.forEach(f -> line(sb, f.label(), f.value()));
        sb.append("\n[메모]\n").append(note == null || note.isBlank() ? "(없음)" : note).append('\n');
        return sb.toString();
    }

    private static void line(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("- ").append(label).append(": ").append(value.strip()).append('\n');
        }
    }

    private static String cut(String text) {
        return text == null || text.length() <= MAX_POLICY_TEXT ? text : text.substring(0, MAX_POLICY_TEXT) + "…";
    }
}
