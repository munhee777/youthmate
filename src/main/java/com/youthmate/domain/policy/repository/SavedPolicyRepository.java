package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.SavedPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SavedPolicyRepository extends JpaRepository<SavedPolicy, Long> {

    // 동시에 두 번 저장해도 unique 위반 없이 한 행만 남게 한다
    @Modifying
    @Query(value = """
            INSERT INTO saved_policies (user_id, policy_id) VALUES (:userId, :policyId)
            ON CONFLICT (user_id, policy_id) DO NOTHING""", nativeQuery = true)
    void saveIfAbsent(long userId, long policyId);

    boolean existsByUserIdAndPolicyId(long userId, long policyId);

    @Modifying
    @Query("delete from SavedPolicy s where s.userId = :userId and s.policyId = :policyId")
    void deleteByUserIdAndPolicyId(long userId, long policyId);
}
