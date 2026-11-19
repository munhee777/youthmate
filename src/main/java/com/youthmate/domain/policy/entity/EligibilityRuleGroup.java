package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.LogicalOperator;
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
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "eligibility_rule_groups")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EligibilityRuleGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_version_id")
    private PolicyVersion policyVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_group_id")
    private EligibilityRuleGroup parentGroup;

    @Enumerated(EnumType.STRING)
    private LogicalOperator logicalOperator;

    private int sortOrder;

    @OneToMany(mappedBy = "group", cascade = CascadeType.PERSIST)
    private List<EligibilityCondition> conditions = new ArrayList<>();

    EligibilityRuleGroup(PolicyVersion policyVersion, EligibilityRuleGroup parentGroup,
                         LogicalOperator logicalOperator, int sortOrder) {
        this.policyVersion = policyVersion;
        this.parentGroup = parentGroup;
        this.logicalOperator = logicalOperator;
        this.sortOrder = sortOrder;
    }

    public void addCondition(EligibilityCondition.Spec spec, int sortOrder) {
        conditions.add(new EligibilityCondition(this, spec, sortOrder));
    }
}
