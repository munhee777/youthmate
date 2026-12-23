package com.youthmate.domain.user.service;

import com.youthmate.domain.user.repository.RefreshTokenStore;
import com.youthmate.domain.user.repository.RefreshTokenStore.ConsumeResult;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.global.security.JwtProperties;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final RefreshTokenStore refreshTokenStore;
    private final JwtProperties jwtProperties;

    public TokenPair issue(long userId) {
        return new TokenPair(createAccessToken(userId), jwtProperties.accessTokenTtl().toSeconds(),
                createRefreshToken(userId));
    }

    public TokenPair rotate(String rawRefreshToken) {
        ConsumeResult result = refreshTokenStore.consume(SecureTokens.hash(rawRefreshToken),
                jwtProperties.refreshReuseGrace());
        switch (result.status()) {
            case VALID -> {
                TokenPair tokens = issue(result.userId());
                refreshTokenStore.linkPrevious(SecureTokens.hash(tokens.refreshToken()),
                        SecureTokens.hash(rawRefreshToken), jwtProperties.refreshReuseGrace());
                return tokens;
            }
            case REUSED -> {
                log.warn("이미 사용된 리프레시 토큰 재사용 감지: userId={}", result.userId());
                refreshTokenStore.deleteAllOf(result.userId());
                throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
            }
            default -> throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
    }

    public void revoke(String rawRefreshToken) {
        refreshTokenStore.delete(SecureTokens.hash(rawRefreshToken));
    }

    private String createAccessToken(long userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .subject(String.valueOf(userId))
                .issuedAt(now)
                .expiresAt(now.plus(jwtProperties.accessTokenTtl()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String createRefreshToken(long userId) {
        String raw = SecureTokens.newRawToken();
        refreshTokenStore.save(SecureTokens.hash(raw), userId, jwtProperties.refreshTokenTtl());
        return raw;
    }

    public record TokenPair(String accessToken, long expiresIn, String refreshToken) {
    }
}
