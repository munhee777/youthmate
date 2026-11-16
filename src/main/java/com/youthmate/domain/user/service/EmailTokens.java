package com.youthmate.domain.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** 메일 토큰 원문 생성과 SHA-256 해시. DB에는 해시(64자 hex)만 저장한다. */
final class EmailTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private EmailTokens() {
    }

    /** 256비트 랜덤 값을 URL에 넣을 수 있는 Base64(43자)로 만든다. */
    static String newRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }
}
