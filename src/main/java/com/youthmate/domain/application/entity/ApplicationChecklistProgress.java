package com.youthmate.domain.application.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 완료한 항목만 행이 있고, 체크를 풀면 지운다
@Entity
@Table(name = "application_checklist_progress")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApplicationChecklistProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long applicationId;

    // policy 모듈은 ID로만 참조
    private Long checklistItemId;

    private Instant completedAt;
}
