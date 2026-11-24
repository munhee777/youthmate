package com.youthmate.domain.application.repository;

import com.youthmate.domain.application.entity.ApplicationDraft;
import com.youthmate.domain.application.enums.DraftQuestionType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationDraftRepository extends JpaRepository<ApplicationDraft, Long> {

    List<ApplicationDraft> findByApplicationIdOrderBySortOrderAscIdAsc(long applicationId);

    Optional<ApplicationDraft> findByIdAndApplicationId(long id, long applicationId);

    long countByApplicationIdAndQuestionType(long applicationId, DraftQuestionType questionType);
}
