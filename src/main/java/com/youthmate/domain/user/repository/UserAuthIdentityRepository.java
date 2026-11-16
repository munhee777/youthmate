package com.youthmate.domain.user.repository;

import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAuthIdentityRepository extends JpaRepository<UserAuthIdentity, Long> {

    Optional<UserAuthIdentity> findByProviderAndLoginEmailNormalized(AuthProvider provider, String loginEmailNormalized);

    Optional<UserAuthIdentity> findByUserIdAndProvider(Long userId, AuthProvider provider);
}
