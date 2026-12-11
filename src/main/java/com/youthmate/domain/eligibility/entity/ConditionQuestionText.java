package com.youthmate.domain.eligibility.entity;

import com.youthmate.domain.policy.enums.ExtractionStatus;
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

@Entity
@Table(name = "condition_question_texts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConditionQuestionText {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String textHash;

    private String displayText;

    @Enumerated(EnumType.STRING)
    private ExtractionStatus status;

    private String model;

    private String promptVersion;

    @CreationTimestamp
    private Instant createdAt;

    public static ConditionQuestionText of(String textHash, String displayText, ExtractionStatus status, String model,
                                           String promptVersion) {
        ConditionQuestionText t = new ConditionQuestionText();
        t.textHash = textHash;
        t.displayText = displayText;
        t.status = status;
        t.model = model;
        t.promptVersion = promptVersion;
        return t;
    }
}
