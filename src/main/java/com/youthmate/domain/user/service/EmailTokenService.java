package com.youthmate.domain.user.service;

import com.youthmate.domain.user.entity.AuthEmailToken;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import com.youthmate.domain.user.repository.AuthEmailTokenRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailTokenService {

    private final AuthEmailTokenRepository tokenRepository;

    @Transactional
    public String issue(UserAuthIdentity identity, EmailTokenPurpose purpose, Duration ttl) {
        Instant now = Instant.now();
        // 벌크 UPDATE는 영속성 컨텍스트에 올라온 토큰과 값이 어긋나서 엔티티로 처리
        tokenRepository.findByIdentityAndPurposeAndUsedAtIsNull(identity, purpose)
                .forEach(token -> token.invalidate(now));

        String rawToken = SecureTokens.newRawToken();
        tokenRepository.save(AuthEmailToken.issue(identity, purpose, SecureTokens.hash(rawToken), now.plus(ttl)));
        return rawToken;
    }

    @Transactional
    public AuthEmailToken consume(String rawToken, EmailTokenPurpose purpose) {
        AuthEmailToken token = tokenRepository.findByTokenHashAndPurpose(SecureTokens.hash(rawToken), purpose)
                .filter(t -> !t.isUsed())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_EMAIL_TOKEN));

        Instant now = Instant.now();
        if (token.isExpired(now)) {
            throw new BusinessException(ErrorCode.EXPIRED_EMAIL_TOKEN);
        }
        token.use(now);
        return token;
    }
}
