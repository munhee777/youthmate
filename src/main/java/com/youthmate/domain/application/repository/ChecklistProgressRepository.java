package com.youthmate.domain.application.repository;

import com.youthmate.domain.application.entity.ApplicationChecklistProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ChecklistProgressRepository extends JpaRepository<ApplicationChecklistProgress, Long> {

    // 두 번 체크해도 unique 위반 없이 한 행만 남게 한다
    @Modifying
    @Query(value = """
            INSERT INTO application_checklist_progress (application_id, checklist_item_id)
            VALUES (:applicationId, :itemId)
            ON CONFLICT (application_id, checklist_item_id) DO NOTHING""", nativeQuery = true)
    void completeIfAbsent(long applicationId, long itemId);

    @Modifying
    @Query("""
            delete from ApplicationChecklistProgress p
            where p.applicationId = :applicationId and p.checklistItemId = :itemId""")
    void uncomplete(long applicationId, long itemId);
}
