package com.youthmate.domain.policy.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "eligibility_condition_values")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityConditionValue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "condition_id")
    private EligibilityCondition condition;

    private String valueCode;

    EligibilityConditionValue(EligibilityCondition condition, String valueCode) {
        this.condition = condition;
        this.valueCode = valueCode;
    }
}
