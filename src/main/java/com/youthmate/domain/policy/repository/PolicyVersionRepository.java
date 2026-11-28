package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.PolicyVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, Long> {

    @Query("select coalesce(max(v.versionNo), 0) from PolicyVersion v where v.policy.id = :policyId")
    int findLatestVersionNo(long policyId);

    // 정부24 중복 연결 후보: 보관되지 않은 온통청년 정책의 최신 제목·기관
    @Query("""
            select new com.youthmate.domain.policy.repository.PolicyVersionRepository$LinkCandidate(
                v.policy.id, v.title, v.agencyName)
            from PolicyVersion v
            where v.policy.archivedAt is null
              and v.versionNo = (select max(v2.versionNo) from PolicyVersion v2 where v2.policy = v.policy)
              and exists (select 1 from PolicySource s where s.policy = v.policy
                          and s.sourceCode = com.youthmate.domain.policy.enums.SourceCode.YOUTH_CENTER)""")
    List<LinkCandidate> findYouthCenterLinkCandidates();

    record LinkCandidate(Long policyId, String title, String agencyName) {
    }
}
