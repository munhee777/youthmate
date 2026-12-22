package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.dto.CategoryCountResponse;
import com.youthmate.domain.policy.dto.PolicyDetailRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.ConditionRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.ConditionValueRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.EmbeddingExcerptRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.EmbeddingSourceRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.GroupRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.RegionRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.SourceRow;
import com.youthmate.domain.policy.dto.PolicySearchCondition;
import com.youthmate.domain.policy.dto.PolicySummaryRow;
import com.youthmate.domain.policy.dto.SimilarPolicyRow;
import com.youthmate.domain.policy.enums.PolicyCategory;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PolicyQueryMapper {

    List<PolicySummaryRow> findPolicies(PolicySearchCondition condition);

    List<PolicySummaryRow> findKeywordMatches(PolicySearchCondition condition);

    long countPolicies(PolicySearchCondition condition);

    List<SimilarPolicyRow> findSimilarPolicies(PolicySearchCondition condition);

    List<EmbeddingSourceRow> findEmbeddingSources();

    List<EmbeddingExcerptRow> findEmbeddingExcerpts();

    Optional<PolicyDetailRow> findDetail(@Param("policyId") long policyId, @Param("today") LocalDate today);

    boolean isActive(long policyId);

    List<PolicyCategory> findCategories(long policyId);

    List<CategoryCountResponse> countByCategory(@Param("today") LocalDate today);

    List<RegionRow> findRegions(long versionId);

    List<SourceRow> findSources(long versionId);

    List<GroupRow> findGroups(long versionId);

    List<ConditionRow> findConditions(long versionId);

    List<ConditionValueRow> findConditionValues(long versionId);
}
