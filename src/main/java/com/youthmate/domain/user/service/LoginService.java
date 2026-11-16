package com.youthmate.domain.user.service;

import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.service.TokenService.TokenPair;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginService {

    private final UserAuthIdentityRepository identityRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    // 계정이 없을 때도 비밀번호 비교 시간을 맞추기 위한 값
    private final String dummyHash;

    public LoginService(UserAuthIdentityRepository identityRepository, PasswordEncoder passwordEncoder,
                        TokenService tokenService) {
        this.identityRepository = identityRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional(readOnly = true)
    public TokenPair login(String email, String password) {
        UserAuthIdentity identity = identityRepository
                .findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, UserAuthIdentity.normalizeEmail(email))
                .orElse(null);
        if (identity == null) {
            passwordEncoder.matches(password, dummyHash);
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!passwordEncoder.matches(password, identity.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!identity.isEmailVerified()) {
            throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        return tokenService.issue(identity.getUser().getId());
    }
}
