package com.youthmate.domain.eligibility.service;

import com.youthmate.domain.eligibility.enums.QuestionKind;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// OTHER 조건 원문(source_excerpt)을 질문 종류로 나눈다. 키워드 기준이라 일부 원문은 잘못 분류될 수 있다
final class ConditionQuestions {

    private static final String EXCLUSION_PREFIX = "참여 제외 대상";

    // 2026-12-08 현재 버전 OTHER 원문을 훑어 정한 목록(건강·복지 수급·가족 상황·보호 이력·출신·범죄·채무)
    private static final Pattern SENSITIVE = Pattern.compile(
            "장애|질병|질환|희귀|정신|중독|난임|임신|임산부|산모|출산|수급|기초생활|차상위|한부모|의료급여|생계급여|주거급여"
                    + "|자립준비|보호종료|아동복지시설|가정위탁|북한이탈|탈북|미혼모|미혼부|가정폭력|성폭력|범죄|다문화|입양|은둔|노숙"
                    + "|채무불이행|신용불량|신용유의|파산|회생");

    private static final Pattern LABEL = Pattern.compile("^[^:\\n]{1,15}:\\s*");
    // "공고문 참조", "별도 문의"처럼 본문 전체가 다른 곳을 가리키는 짧은 문장. 괄호 안 참조는 본문이 따로 있어 제외
    private static final Pattern REFERENCE_ONLY = Pattern.compile(
            "(참조|참고|문의|확인( ?(필요|필수|요망))?|(안내|확정|공지|모집|추진) 예정|공지|따름|알림|참고할 것"
                    + "|(참고|참조|확인)[^.]{0,8}바랍니다)[.\\s]*$"
                    + "|^(없음|해당없음|제한없음)[.\\s]*$");
    private static final int REFERENCE_ONLY_MAX_LENGTH = 40;
    // 온통청년의 뜻 없는 "기타". 학력·취업 상태는 함께 온 다른 값을 프로필로 이미 비교하므로 "기타"만 남는다
    private static final Pattern UNSPECIFIED = Pattern.compile("^(학력|취업 상태): (.+, )?기타$|^(전공|특화 대상): 기타$");

    private ConditionQuestions() {
    }

    static QuestionKind classify(String text) {
        if (SENSITIVE.matcher(text).find()) {
            return QuestionKind.SENSITIVE;
        }
        if (UNSPECIFIED.matcher(text).matches()) {
            return QuestionKind.NOT_ASKABLE;
        }
        String body = LABEL.matcher(text).replaceFirst("").strip();
        if (body.length() <= REFERENCE_ONLY_MAX_LENGTH && REFERENCE_ONLY.matcher(body).find()) {
            return QuestionKind.NOT_ASKABLE;
        }
        return isExclusion(text) ? QuestionKind.EXCLUSION : QuestionKind.CONDITION;
    }

    // 수집기가 붙이는 라벨 중 뜻이 없는 세 가지만 뗀다(소득:·학력: 같은 라벨은 조건의 일부다)
    private static final Pattern STRIP_LABEL = Pattern.compile("^(?:지원대상|추가 자격|선정기준)\\s*:\\s*");
    private static final Pattern LINE_BULLET = Pattern.compile("^(?:[○●◎❍◦▪■□▶▷▸▹◆◇·•ㆍ]\\s*|[-*]\\s+)(?=\\S)");
    private static final int REWRITE_MIN_LENGTH = 100;

    // 표시용 규칙 정리: 라벨 접두, \r, 줄머리 목록 기호, 연속 공백·빈 줄. 숫자·부정어 같은 글자는 건드리지 않는다
    static String tidy(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        normalized = STRIP_LABEL.matcher(normalized.stripLeading()).replaceFirst("");
        String tidy = normalized.lines()
                .map(line -> LINE_BULLET.matcher(line.strip().replaceAll("[ \\t\\u00A0]+", " ")).replaceFirst(""))
                .filter(line -> !line.isBlank())
                .collect(Collectors.joining("\n"));
        return tidy.isEmpty() ? text.strip() : tidy;
    }

    // 일반 조건이고 정리 뒤에도 긴 원문만 AI로 다듬는다(시범에서 짧은 문장은 나아지지 않았다)
    static boolean needsRewrite(String text) {
        return classify(text) == QuestionKind.CONDITION && tidy(text).length() >= REWRITE_MIN_LENGTH;
    }

    // 민감 조건도 제외 대상 문장이면 "해당 안 됨"이 충족 쪽이다
    static boolean isExclusion(String text) {
        return text.startsWith(EXCLUSION_PREFIX);
    }

    static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }
}
