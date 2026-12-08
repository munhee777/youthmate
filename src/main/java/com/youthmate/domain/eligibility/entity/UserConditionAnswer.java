package com.youthmate.domain.eligibility.entity;

import com.youthmate.domain.eligibility.enums.ConditionAnswer;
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

@Entity
@Table(name = "user_condition_answers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserConditionAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // user 모듈은 ID로만 참조
    private Long userId;

    private String textHash;

    @Enumerated(EnumType.STRING)
    private ConditionAnswer answer;

    private Instant answeredAt;

    private Instant updatedAt;
}
