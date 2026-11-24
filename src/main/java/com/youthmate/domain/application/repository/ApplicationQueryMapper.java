package com.youthmate.domain.application.repository;

import com.youthmate.domain.application.draft.DraftInput;
import com.youthmate.domain.application.dto.ApplicationRow;
import com.youthmate.domain.application.dto.ChecklistItemResponse;
import com.youthmate.domain.application.dto.StatusHistoryResponse;
import com.youthmate.domain.application.enums.ApplicationProgress;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ApplicationQueryMapper {

    Optional<Long> findCurrentVersionId(long policyId);

    boolean existsInProgress(@Param("userId") long userId, @Param("policyId") long policyId);

    Optional<Long> findInProgressId(@Param("userId") long userId, @Param("policyId") long policyId);

    List<ApplicationRow> findByUser(@Param("userId") long userId,
                                    @Param("statuses") List<ApplicationProgress> statuses,
                                    @Param("today") LocalDate today,
                                    @Param("size") int size, @Param("offset") long offset);

    long countByUser(@Param("userId") long userId, @Param("statuses") List<ApplicationProgress> statuses);

    Optional<ApplicationRow> findOne(@Param("userId") long userId, @Param("applicationId") long applicationId,
                                     @Param("today") LocalDate today);

    List<StatusHistoryResponse> findHistory(long applicationId);

    List<ChecklistItemResponse> findChecklist(long applicationId);

    Optional<DraftInput.PolicyPart> findDraftPolicy(long policyVersionId);

    boolean isChecklistItemOf(@Param("applicationId") long applicationId, @Param("itemId") long itemId);
}
