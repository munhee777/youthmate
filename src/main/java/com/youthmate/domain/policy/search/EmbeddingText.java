package com.youthmate.domain.policy.search;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

// 정책 공개 정보로 임베딩할 글을 만든다. 같은 내용이면 같은 글·해시가 나와야 다시 호출하지 않는다
public final class EmbeddingText {

    // 글 조립 방식을 바꾸면 올린다(모든 정책이 다시 임베딩된다)
    static final String FORMAT_VERSION = "1";
    static final int MAX_LENGTH = 4000;

    private EmbeddingText() {
    }

    public static String build(String title, String agencyName, String description, String supportContent,
                               Collection<String> excerpts) {
        List<String> parts = new ArrayList<>();
        parts.add(normalize(title));
        parts.add(normalize(agencyName));
        String desc = normalize(description);
        String support = normalize(supportContent);
        parts.add(desc);
        if (!support.equals(desc)) {
            parts.add(support);
        }
        excerpts.stream().map(EmbeddingText::normalize).distinct().sorted().forEach(parts::add);
        String text = String.join("\n", parts.stream().filter(p -> !p.isEmpty()).toList());
        // 발췌가 맨 뒤라 넘치면 발췌부터 잘린다
        if (text.length() <= MAX_LENGTH) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
        return text.substring(0, end);
    }

    public static String hash(String model, String text) {
        return hash(FORMAT_VERSION, model, text);
    }

    static String hash(String formatVersion, String model, String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((formatVersion + "\n" + model + "\n" + text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String normalize(String value) {
        return Objects.requireNonNullElse(value, "").replaceAll("\\s+", " ").strip();
    }
}
