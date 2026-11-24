package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.RegionScopeType;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

// 생성 후 불변: 내용이 바뀌면 새 버전을 만든다
@Entity
@Table(name = "policy_versions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_id")
    private Policy policy;

    private int versionNo;

    private String title;

    private String description;

    private String supportContent;

    private String agencyName;

    @Enumerated(EnumType.STRING)
    private RegionScopeType regionScopeType;

    @Enumerated(EnumType.STRING)
    private ApplicationPeriodType applicationPeriodType;

    private LocalDate applicationStartDate;

    private LocalDate applicationEndDate;

    private String applicationMethod;

    private String applicationUrl;

    @CreationTimestamp
    private Instant createdAt;

    @OneToMany(mappedBy = "policyVersion", cascade = CascadeType.PERSIST)
    private List<PolicyVersionRegionTarget> regionTargets = new ArrayList<>();

    // 부모 그룹이 자식보다 먼저 저장되도록 루트부터 순서대로 담는다
    @OneToMany(mappedBy = "policyVersion", cascade = CascadeType.PERSIST)
    private List<EligibilityRuleGroup> ruleGroups = new ArrayList<>();

    @OneToMany(mappedBy = "policyVersion", cascade = CascadeType.PERSIST)
    private List<PolicyChecklistItem> checklistItems = new ArrayList<>();

    @OneToMany(mappedBy = "policyVersion", cascade = CascadeType.PERSIST)
    private List<PolicyVersionSource> sources = new ArrayList<>();

    public static PolicyVersion create(Policy policy, int versionNo, Content content) {
        PolicyVersion version = new PolicyVersion();
        version.policy = policy;
        version.versionNo = versionNo;
        version.title = content.title();
        version.description = content.description();
        version.supportContent = content.supportContent();
        version.agencyName = content.agencyName();
        version.regionScopeType = content.regionScopeType();
        version.applicationPeriodType = content.applicationPeriodType();
        version.applicationStartDate = content.applicationStartDate();
        version.applicationEndDate = content.applicationEndDate();
        version.applicationMethod = content.applicationMethod();
        version.applicationUrl = content.applicationUrl();
        return version;
    }

    public void addChecklistItem(PolicyChecklistItem.Spec spec) {
        checklistItems.add(new PolicyChecklistItem(this, spec, checklistItems.size()));
    }

    public void addSource(PolicySource source, boolean primary) {
        sources.add(new PolicyVersionSource(this, source, primary));
    }

    public void addRegionTarget(long regionId) {
        regionTargets.add(new PolicyVersionRegionTarget(this, regionId));
    }

    public EligibilityRuleGroup addRuleGroup(EligibilityRuleGroup parent, LogicalOperator operator,
                                             int sortOrder) {
        EligibilityRuleGroup group = new EligibilityRuleGroup(this, parent, operator, sortOrder);
        ruleGroups.add(group);
        return group;
    }

    public record Content(
            String title,
            String description,
            String supportContent,
            String agencyName,
            RegionScopeType regionScopeType,
            ApplicationPeriodType applicationPeriodType,
            LocalDate applicationStartDate,
            LocalDate applicationEndDate,
            String applicationMethod,
            String applicationUrl) {
    }
}
