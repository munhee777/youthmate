package com.youthmate.domain.user.service;

import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final UserAuthIdentityRepository identityRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final RefreshTokenStore refreshTokenStore;
    private final AuthRateLimits rateLimits;

    // 탈퇴: 비밀번호를 다시 확인한 뒤 로그인 토큰을 폐기하고 사용자와 하위 데이터를 바로 지운다(14.1)
    @Transactional
    public void withdraw(long userId, String password) {
        UserAuthIdentity identity = identityRepository.findByUserIdAndProvider(userId, AuthProvider.LOCAL)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        String email = identity.getLoginEmailNormalized();
        // 탈취된 액세스 토큰으로 비밀번호를 무차별 대입하지 못하도록 로그인과 같은 실패 횟수를 센다
        rateLimits.ensureLoginNotLocked(email);
        if (!passwordEncoder.matches(password, identity.getPasswordHash())) {
            rateLimits.recordLoginFailure(email);
            throw new BusinessException(ErrorCode.PASSWORD_MISMATCH);
        }
        rateLimits.resetLoginFailures(email);
        // 토큰을 먼저 폐기한다. 삭제가 실패해도 다시 로그인하면 되지만, 반대 순서면 지운 계정의 토큰이 남을 수 있다
        refreshTokenStore.deleteAllOf(userId);
        userRepository.deleteUser(userId);
    }
}
