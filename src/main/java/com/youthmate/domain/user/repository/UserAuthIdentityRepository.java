package com.youthmate.domain.user.repository;

import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserAuthIdentityRepository extends JpaRepository<UserAuthIdentity, Long> {

    Optional<UserAuthIdentity> findByProviderAndLoginEmailNormalized(AuthProvider provider, String loginEmailNormalized);

    // 같은 이메일 가입이 겹쳐도 unique 위반 없이 먼저 온 한 행만 남게 한다. 이미 있으면 0
    @Modifying
    @Query(value = """
            INSERT INTO user_auth_identities (user_id, provider, provider_subject, login_email_normalized, password_hash)
            VALUES (:userId, 'LOCAL', CAST(:userId AS varchar), :email, :passwordHash)
            ON CONFLICT (login_email_normalized) WHERE provider = 'LOCAL' DO NOTHING""", nativeQuery = true)
    int insertLocalIfAbsent(long userId, String email, String passwordHash);

    Optional<UserAuthIdentity> findByUserIdAndProvider(Long userId, AuthProvider provider);
}
