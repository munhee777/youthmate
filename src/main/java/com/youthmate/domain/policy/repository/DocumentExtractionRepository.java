package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.entity.DocumentExtraction;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentExtractionRepository extends JpaRepository<DocumentExtraction, Long> {

    Optional<DocumentExtraction> findByTextHash(String textHash);
}
