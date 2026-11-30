package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.PolicySource;
import com.youthmate.domain.policy.enums.SourceCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PolicySourceRepository extends JpaRepository<PolicySource, Long> {

    Optional<PolicySource> findBySourceCodeAndExternalPolicyId(SourceCode sourceCode, String externalPolicyId);

    // 추가 출처(버전 없음)가 사라져도 주 출처가 만든 정책은 보관하지 않는다
    @Query("""
            select s from PolicySource s join fetch s.policy p
            where s.sourceCode = :sourceCode and s.lastCheckedAt < :before and p.archivedAt is null
              and exists (select 1 from PolicyVersionSource vs where vs.policySource = s)""")
    List<PolicySource> findNotSeenSince(SourceCode sourceCode, Instant before);

    // 응답에서 사라진 추가 출처의 옛 비교 결과가 판정에 계속 남지 않게 끈다
    @Modifying(flushAutomatically = true)
    @Query("""
            update PolicySource s set s.ageConflict = false, s.periodConflict = false
            where s.sourceCode = :sourceCode and s.lastCheckedAt < :before""")
    void clearConflictsNotSeenSince(SourceCode sourceCode, Instant before);

    @Query("select count(vs) > 0 from PolicyVersionSource vs where vs.policySource = :source")
    boolean hasVersions(PolicySource source);
}
