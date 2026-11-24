package com.youthmate.domain.policy.entity;

import jakarta.persistence.Column;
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
@Table(name = "policy_version_sources")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyVersionSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_version_id")
    private PolicyVersion policyVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_source_id")
    private PolicySource policySource;

    @Column(name = "is_primary")
    private boolean primary;

    PolicyVersionSource(PolicyVersion policyVersion, PolicySource policySource, boolean primary) {
        this.policyVersion = policyVersion;
        this.policySource = policySource;
        this.primary = primary;
    }
}
