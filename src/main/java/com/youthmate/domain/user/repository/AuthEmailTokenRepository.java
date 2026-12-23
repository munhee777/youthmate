package com.youthmate.domain.user.repository;

import com.youthmate.domain.user.entity.AuthEmailToken;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AuthEmailTokenRepository extends JpaRepository<AuthEmailToken, Long> {

    // 같은 링크를 겹쳐 보내도 한 번만 쓰이도록 잠그고 읽는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AuthEmailToken> findByTokenHashAndPurpose(String tokenHash, EmailTokenPurpose purpose);

    List<AuthEmailToken> findByIdentityAndPurposeAndUsedAtIsNull(UserAuthIdentity identity, EmailTokenPurpose purpose);
}
