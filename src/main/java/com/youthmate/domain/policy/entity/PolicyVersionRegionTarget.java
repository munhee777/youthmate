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
@Table(name = "policy_version_region_targets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyVersionRegionTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_version_id")
    private PolicyVersion policyVersion;

    // region 모듈은 ID로만 참조
    private Long regionId;

    PolicyVersionRegionTarget(PolicyVersion policyVersion, long regionId) {
        this.policyVersion = policyVersion;
        this.regionId = regionId;
    }
}
