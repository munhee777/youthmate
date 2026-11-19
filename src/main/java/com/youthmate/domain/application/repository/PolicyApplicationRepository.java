package com.youthmate.domain.application.repository;

import com.youthmate.domain.application.entity.PolicyApplication;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyApplicationRepository extends JpaRepository<PolicyApplication, Long> {

    Optional<PolicyApplication> findByIdAndUserId(long id, long userId);
}
