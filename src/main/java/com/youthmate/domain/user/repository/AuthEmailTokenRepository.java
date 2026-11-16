package com.youthmate.domain.user.repository;

import com.youthmate.domain.user.entity.AuthEmailToken;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthEmailTokenRepository extends JpaRepository<AuthEmailToken, Long> {

    Optional<AuthEmailToken> findByTokenHashAndPurpose(String tokenHash, EmailTokenPurpose purpose);

    List<AuthEmailToken> findByIdentityAndPurposeAndUsedAtIsNull(UserAuthIdentity identity, EmailTokenPurpose purpose);
}
