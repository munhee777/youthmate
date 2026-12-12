package com.youthmate.domain.eligibility.service;

import com.youthmate.domain.eligibility.entity.ConditionQuestionText;
import com.youthmate.domain.eligibility.repository.ConditionQuestionTextRepository;
import com.youthmate.domain.eligibility.repository.EligibilityQueryMapper;
import com.youthmate.domain.policy.collect.QuestionTextSync;
import com.youthmate.domain.policy.enums.ExtractionStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

// 정책 동기화 뒤에 캐시에 없는 원문 조건만 AI로 다듬는다. 같은 원문은 다시 부르지 않아 표시 문장이 매일 바뀌지 않는다
@Slf4j
@Service
@RequiredArgsConstructor
public class ConditionQuestionTextSyncService implements QuestionTextSync {

    private static final int MAX_LENGTH = 1000;
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final Pattern NEGATION = Pattern.compile("제외|아닌|없는|않은");

    private final EligibilityQueryMapper mapper;
    private final ConditionQuestionTextRepository repository;
    private final ConditionQuestionTextClient client;
    private final ConditionQuestionTextProperties properties;

    @Override
    public int sync() {
        if (!properties.enabled()) {
            return 0;
        }
        Set<String> cached = repository.findAllTextHashes();
        List<String> targets = mapper.findOtherExcerpts().stream()
                .filter(ConditionQuestions::needsRewrite)
                .filter(t -> !cached.contains(ConditionQuestions.hash(t)))
                .limit(properties.maxCallsPerRun())
                .toList();
        int saved = 0;
        int failures = 0;
        int consecutive = 0;
        for (String source : targets) {
            String result;
            try {
                result = client.rewrite(source);
            } catch (RuntimeException e) {
                // 일시 오류는 저장하지 않고 다음 실행에서 다시 시도한다. 연달아 실패하면 인증·과금 문제일 수 있어 멈춘다
                failures++;
                log.warn("원문 질문 다듬기 실패: {}", e.getClass().getSimpleName());
                if (++consecutive >= MAX_CONSECUTIVE_FAILURES) {
                    break;
                }
                continue;
            }
            consecutive = 0;
            String hash = ConditionQuestions.hash(source);
            String text = result == null ? "" : result.strip();
            boolean fallback = text.isEmpty() || text.length() > MAX_LENGTH;
            // 시범에서 규칙을 어긴 13건이 모두 의미 동일이었다. 막지 않고 종류만 남긴다(원문·결과는 남기지 않는다)
            List<String> violations = fallback ? List.of() : violations(source, text);
            if (!violations.isEmpty()) {
                log.info("원문 질문 다듬기 규칙 위반 {}: {}", hash.substring(0, 8), violations);
            }
            try {
                repository.save(fallback
                        ? ConditionQuestionText.of(hash, "", ExtractionStatus.FALLBACK, client.model(),
                                ConditionQuestionTextClient.PROMPT_VERSION)
                        : ConditionQuestionText.of(hash, text, ExtractionStatus.ACCEPTED, client.model(),
                                ConditionQuestionTextClient.PROMPT_VERSION));
            } catch (DataIntegrityViolationException e) {
                // 다른 곳에서 먼저 저장한 같은 원문이다. 그 원문만 건너뛴다
                log.info("원문 질문 다듬기 이미 저장됨 {}", hash.substring(0, 8));
                continue;
            }
            if (!fallback) {
                saved++;
            }
        }
        log.info("원문 질문 다듬기: 대상 {}건 중 {}건 저장, 실패 {}건", targets.size(), saved, failures);
        return saved;
    }

    static List<String> violations(String source, String result) {
        List<String> reasons = new ArrayList<>();
        if (!numbers(result).containsAll(numbers(source))) {
            reasons.add("NUMBER");
        }
        if (count(NEGATION, source) != count(NEGATION, result)) {
            reasons.add("NEGATION");
        }
        if (result.length() > source.length() * 1.5 || result.length() < source.length() * 0.3) {
            reasons.add("LENGTH");
        }
        return reasons;
    }

    private static Set<String> numbers(String text) {
        Matcher m = NUMBER.matcher(text);
        Set<String> found = new java.util.HashSet<>();
        while (m.find()) {
            found.add(m.group());
        }
        return found;
    }

    private static int count(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }
}
