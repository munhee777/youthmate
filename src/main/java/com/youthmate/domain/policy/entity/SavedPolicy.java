package com.youthmate.domain.policy.entity;

import jakarta.persistence.Entity;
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
@Table(name = "saved_policies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SavedPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // user 모듈은 ID로만 참조
    private Long userId;

    private Long policyId;

    @CreationTimestamp
    private Instant createdAt;
}
