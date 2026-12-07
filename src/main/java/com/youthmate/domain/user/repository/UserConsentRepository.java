package com.youthmate.domain.user.repository;

import com.youthmate.domain.user.entity.UserConsent;
import com.youthmate.domain.user.enums.ConsentType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserConsentRepository extends JpaRepository<UserConsent, Long> {

    Optional<UserConsent> findByUserIdAndConsentTypeAndDocumentVersion(long userId, ConsentType type, String documentVersion);
}
