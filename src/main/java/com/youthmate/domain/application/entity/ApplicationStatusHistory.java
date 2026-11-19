package com.youthmate.domain.application.entity;

import com.youthmate.domain.application.enums.ApplicationProgress;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "application_status_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApplicationStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private PolicyApplication application;

    @Enumerated(EnumType.STRING)
    private ApplicationProgress previousStatus;

    @Enumerated(EnumType.STRING)
    private ApplicationProgress newStatus;

    private Instant changedAt;

    static ApplicationStatusHistory of(PolicyApplication application, ApplicationProgress previous,
                                       ApplicationProgress next, Instant now) {
        ApplicationStatusHistory history = new ApplicationStatusHistory();
        history.application = application;
        history.previousStatus = previous;
        history.newStatus = next;
        history.changedAt = now;
        return history;
    }
}
