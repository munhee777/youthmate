package com.youthmate.domain.eligibility.repository;

import com.youthmate.domain.eligibility.entity.EligibilityAssessment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EligibilityAssessmentRepository extends JpaRepository<EligibilityAssessment, Long> {

    Optional<EligibilityAssessment> findByUserIdAndPolicyVersionIdAndProfileRevision(
            Long userId, Long policyVersionId, int profileRevision);
}
