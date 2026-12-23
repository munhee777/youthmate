package com.youthmate.domain.application.repository;

import com.youthmate.domain.application.entity.PolicyApplication;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PolicyApplicationRepository extends JpaRepository<PolicyApplication, Long> {

    Optional<PolicyApplication> findByIdAndUserId(long id, long userId);

    // 사용자 행도 잠글 때는 사용자 → 신청 순서로 잠근다(교착 방지)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from PolicyApplication a where a.id = :id and a.userId = :userId")
    Optional<PolicyApplication> findByIdAndUserIdForUpdate(long id, long userId);
}
