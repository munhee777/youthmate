package com.youthmate.domain.eligibility.repository;

import com.youthmate.domain.eligibility.entity.UserConditionAnswer;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserConditionAnswerRepository extends JpaRepository<UserConditionAnswer, Long> {

    // 같은 원문에 동시에 답해도 unique 위반 없이 마지막 답 한 행만 남게 한다. 영속성 컨텍스트에 옛 답이 남지 않도록 비운다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO user_condition_answers (user_id, text_hash, answer) VALUES (:userId, :textHash, :answer)
            ON CONFLICT (user_id, text_hash) DO UPDATE SET answer = EXCLUDED.answer, updated_at = now()""",
            nativeQuery = true)
    void upsert(long userId, String textHash, String answer);

    List<UserConditionAnswer> findByUserIdAndTextHashIn(long userId, Collection<String> textHashes);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from UserConditionAnswer a where a.userId = :userId and a.textHash = :textHash")
    void deleteByUserIdAndTextHash(long userId, String textHash);
}
