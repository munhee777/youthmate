package com.youthmate.domain.eligibility.repository;

import com.youthmate.domain.eligibility.entity.ConditionQuestionText;
import com.youthmate.domain.policy.enums.ExtractionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ConditionQuestionTextRepository extends JpaRepository<ConditionQuestionText, Long> {

    List<ConditionQuestionText> findByTextHashInAndStatus(Collection<String> textHashes, ExtractionStatus status);

    @Query("select t.textHash from ConditionQuestionText t")
    Set<String> findAllTextHashes();
}
