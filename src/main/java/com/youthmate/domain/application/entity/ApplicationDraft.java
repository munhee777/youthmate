package com.youthmate.domain.application.entity;

import com.youthmate.domain.application.enums.DraftQuestionType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "application_drafts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApplicationDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long applicationId;

    @Enumerated(EnumType.STRING)
    private DraftQuestionType questionType;

    private String question;

    private Integer charLimit;

    private String aiDraft;

    private String answer;

    private int sortOrder;

    private String model;

    private Instant generatedAt;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    public static ApplicationDraft common(long applicationId, DraftQuestionType type) {
        return create(applicationId, type, type.commonQuestion(), null, type.ordinal());
    }

    // 공통 문항 뒤에 붙도록 정렬 순서를 정한다
    public static ApplicationDraft custom(long applicationId, String question, Integer charLimit, int sortOrder) {
        return create(applicationId, DraftQuestionType.CUSTOM, question, charLimit, sortOrder);
    }

    private static ApplicationDraft create(long applicationId, DraftQuestionType type, String question,
                                           Integer charLimit, int sortOrder) {
        ApplicationDraft draft = new ApplicationDraft();
        draft.applicationId = applicationId;
        draft.questionType = type;
        draft.question = question;
        draft.charLimit = charLimit;
        draft.answer = "";
        draft.sortOrder = sortOrder;
        return draft;
    }

    // 새 초안은 고친 글도 덮어쓴다. 고친 글이 있을 때의 확인은 화면에서 받는다
    public void applyGenerated(String text, String model, Instant now) {
        this.aiDraft = text;
        this.answer = text;
        this.model = model;
        this.generatedAt = now;
    }

    public void editAnswer(String answer) {
        this.answer = answer;
    }
}
