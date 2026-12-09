package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.Policy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PolicyRepository extends JpaRepository<Policy, Long> {

    // 벡터 컬럼은 엔티티에 매핑하지 않아(의존성 추가 없이) 문자열 표현을 vector로 바꿔 저장한다
    @Modifying
    @Query(value = """
            INSERT INTO policy_embeddings (policy_id, text_hash, model, embedding)
            VALUES (:policyId, :textHash, :model, CAST(:embedding AS vector))
            ON CONFLICT (policy_id) DO UPDATE SET text_hash = EXCLUDED.text_hash, model = EXCLUDED.model,
                embedding = EXCLUDED.embedding, updated_at = now()""", nativeQuery = true)
    void upsertEmbedding(long policyId, String textHash, String model, String embedding);
}
