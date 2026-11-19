package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.PolicySource;
import com.youthmate.domain.policy.enums.SourceCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PolicySourceRepository extends JpaRepository<PolicySource, Long> {

    Optional<PolicySource> findBySourceCodeAndExternalPolicyId(SourceCode sourceCode, String externalPolicyId);

    @Query("""
            select s from PolicySource s join fetch s.policy p
            where s.sourceCode = :sourceCode and s.lastCheckedAt < :before and p.archivedAt is null""")
    List<PolicySource> findNotSeenSince(SourceCode sourceCode, Instant before);
}
