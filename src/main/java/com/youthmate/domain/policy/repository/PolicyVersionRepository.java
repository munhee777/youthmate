package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.PolicyVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, Long> {

    @Query("select coalesce(max(v.versionNo), 0) from PolicyVersion v where v.policy.id = :policyId")
    int findLatestVersionNo(long policyId);
}
