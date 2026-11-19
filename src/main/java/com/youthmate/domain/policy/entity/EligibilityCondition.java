package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.ComparisonOperator;
import com.youthmate.domain.policy.enums.EligibilityAttribute;
import com.youthmate.domain.policy.enums.ReferenceDateRule;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "eligibility_conditions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private EligibilityRuleGroup group;

    @Enumerated(EnumType.STRING)
    private EligibilityAttribute attributeCode;

    @Enumerated(EnumType.STRING)
    private ComparisonOperator comparisonOperator;

    private Long valueNumber;

    private Long valueNumberUpper;

    @Enumerated(EnumType.STRING)
    private ReferenceDateRule referenceDateRule;

    private LocalDate referenceDate;

    private String sourceExcerpt;

    private boolean manualReviewRequired;

    private int sortOrder;

    @OneToMany(mappedBy = "condition", cascade = CascadeType.PERSIST)
    private List<EligibilityConditionValue> values = new ArrayList<>();

    EligibilityCondition(EligibilityRuleGroup group, Spec spec, int sortOrder) {
        this.group = group;
        this.attributeCode = spec.attribute();
        this.comparisonOperator = spec.operator();
        this.valueNumber = spec.value();
        this.valueNumberUpper = spec.valueUpper();
        this.referenceDateRule = spec.referenceDateRule();
        this.sourceExcerpt = spec.sourceExcerpt();
        this.manualReviewRequired = spec.manualReviewRequired();
        this.sortOrder = sortOrder;
        spec.codes().stream().sorted().forEach(code -> values.add(new EligibilityConditionValue(this, code)));
    }

    public record Spec(
            EligibilityAttribute attribute,
            ComparisonOperator operator,
            Long value,
            Long valueUpper,
            Set<String> codes,
            ReferenceDateRule referenceDateRule,
            String sourceExcerpt,
            boolean manualReviewRequired) {
    }
}
