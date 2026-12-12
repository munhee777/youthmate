package com.youthmate.domain.eligibility.repository;

import com.youthmate.domain.eligibility.dto.EligibilityRows.ApplicantRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.ConditionRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.GroupRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.OtherConditionRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.TargetRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.ValueRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.VersionRow;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface EligibilityQueryMapper {

    Optional<ApplicantRow> findApplicant(long userId);

    List<VersionRow> findCurrentVersions(@Param("policyId") Long policyId, @Param("today") LocalDate today);

    List<VersionRow> findCurrentVersionsByPolicyIds(@Param("policyIds") Collection<Long> policyIds,
                                                    @Param("today") LocalDate today);

    List<TargetRow> findTargets(@Param("versionIds") Collection<Long> versionIds,
                                @Param("regionIds") Collection<Long> regionIds);

    List<GroupRow> findGroups(@Param("versionIds") Collection<Long> versionIds);

    List<ConditionRow> findConditions(@Param("versionIds") Collection<Long> versionIds);

    List<ValueRow> findValues(@Param("versionIds") Collection<Long> versionIds);

    List<OtherConditionRow> findOtherConditions(long versionId);

    List<String> findOtherExcerpts();
}
