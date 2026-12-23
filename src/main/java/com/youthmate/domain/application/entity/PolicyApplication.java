package com.youthmate.domain.application.entity;

import com.youthmate.domain.application.enums.ApplicationProgress;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "policy_applications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // user·policy 모듈은 ID로만 참조
    private Long userId;

    private Long policyVersionId;

    @Enumerated(EnumType.STRING)
    private ApplicationProgress status;

    private Instant submittedAt;

    private String draftNote;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @OneToMany(mappedBy = "application", cascade = CascadeType.PERSIST)
    private List<ApplicationStatusHistory> history = new ArrayList<>();

    public static PolicyApplication start(long userId, long policyVersionId, Instant now) {
        PolicyApplication application = new PolicyApplication();
        application.userId = userId;
        application.policyVersionId = policyVersionId;
        application.status = ApplicationProgress.PREPARING;
        application.history.add(ApplicationStatusHistory.of(application, null, ApplicationProgress.PREPARING, now));
        return application;
    }

    public boolean isEditable() {
        return status == ApplicationProgress.PREPARING || status == ApplicationProgress.SUBMITTED;
    }

    public void changeDraftNote(String note) {
        this.draftNote = note == null || note.isBlank() ? null : note.strip();
    }

    // submittedAt은 SUBMITTED로 바꿀 때만 사용하고, 정정으로 다시 제출함이 되면 생략 시 기존 값을 유지
    public void changeStatus(ApplicationProgress next, Instant submittedAt, Instant now) {
        if (!status.canChangeTo(next)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION);
        }
        if (next == ApplicationProgress.SUBMITTED) {
            Instant value = submittedAt != null ? submittedAt : this.submittedAt;
            // DB가 담지 못하는 먼 과거(기원전 4713년 이전)도 함께 거른다
            if (value == null || value.isBefore(Instant.EPOCH) || value.isAfter(now)) {
                throw new BusinessException(ErrorCode.INVALID_SUBMITTED_AT);
            }
            this.submittedAt = value;
        } else if (next == ApplicationProgress.PREPARING) {
            this.submittedAt = null;
        }
        history.add(ApplicationStatusHistory.of(this, status, next, now));
        this.status = next;
    }
}
