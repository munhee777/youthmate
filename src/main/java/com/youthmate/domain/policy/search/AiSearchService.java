package com.youthmate.domain.policy.search;

import com.youthmate.domain.policy.dto.AiSearchResponse;
import com.youthmate.domain.policy.dto.PolicySearchCondition;
import com.youthmate.domain.policy.dto.PolicySummaryRow;
import com.youthmate.domain.policy.dto.PolicySummaryResponse;
import com.youthmate.domain.policy.dto.SimilarPolicyRow;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import com.youthmate.domain.region.dto.RegionFilter;
import com.youthmate.domain.region.service.RegionService;
import com.youthmate.domain.user.service.AiConsentService;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.global.ratelimit.RateLimiter;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Service;

// 검색어를 임베딩해 정책 벡터와 거리순으로 찾는다. 검색어는 개인정보일 수 있어 로그에는 길이와 시간만 남긴다
@Slf4j
@Service
@RequiredArgsConstructor
public class AiSearchService {

    static final int RESULT_SIZE = 20;
    static final int KEYWORD_MATCH_SIZE = 5;
    // 제목은 대개 정식 이름이라 이름 검색은 줄임말을 푼 말로도 찾는다
    private static final Map<String, String> ABBREVIATIONS = Map.of("국취제", "국민취업지원", "알바", "아르바이트");
    private static final List<ApplicationStatus> OPEN_STATUSES =
            List.of(ApplicationStatus.OPEN, ApplicationStatus.UPCOMING, ApplicationStatus.TO_BE_ANNOUNCED);
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    // 한국 날짜가 키에 들어가므로 하루보다 조금 길게 둔다
    private static final Duration LIMIT_WINDOW = Duration.ofHours(25);
    // 블로킹 HTTP 호출을 공용 풀이 아닌 가상 스레드에서 기다린다
    private static final ExecutorService EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

    private final EmbeddingModel embeddingModel;
    private final PolicyQueryMapper policyQueryMapper;
    private final RegionService regionService;
    private final AiConsentService aiConsentService;
    private final RateLimiter rateLimiter;
    private final AiSearchProperties properties;

    public AiSearchResponse search(long userId, String query, String regionCode, List<ApplicationStatus> statuses,
                                     List<PolicyCategory> categories, boolean includeClosed,
                                     boolean ignoreQueryRegion) {
        if (!properties.enabled()) {
            throw new BusinessException(ErrorCode.AI_SEARCH_UNAVAILABLE);
        }
        if (!aiConsentService.isAgreed(userId)) {
            throw new BusinessException(ErrorCode.AI_CONSENT_REQUIRED);
        }
        String keyword = query.strip();
        String queryRegion = null;
        // 화면에서 고른 지역이 있으면 검색어는 읽지 않는다
        if ((regionCode == null || regionCode.isBlank()) && !ignoreQueryRegion) {
            var detected = QueryRegion.detect(keyword, regionService.findAllNames());
            if (detected.isPresent()) {
                regionCode = detected.get().code();
                queryRegion = detected.get().name();
            }
        }
        RegionFilter region = regionCode == null || regionCode.isBlank() ? null : regionService.resolveFilter(regionCode);
        String nameKeyword = Arrays.stream(keyword.split("\\s+"))
                .map(ABBREVIATIONS::get)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        List<Long> matchIds = region == null ? null : region.matchIds();
        List<Long> excludeIds = region == null ? null : region.excludeIds();
        LocalDate today = LocalDate.now(KOREA);
        // 상태를 직접 고르지 않았다면 마감 정책은 기본으로 뺀다. 직접 고른 값은 그대로 따른다
        List<ApplicationStatus> appliedStatuses =
                (statuses == null || statuses.isEmpty()) && !includeClosed ? OPEN_STATUSES : statuses;
        // AI 결과와 겹치는 정책을 거르고도 5건을 채우도록 AI 결과 최대치만큼 더 읽는다
        // 원래 검색어를 앞에 두어, 줄임말 그대로 적힌 제목이 5건 밖으로 밀리지 않게 한다
        List<PolicySearchCondition> keywordConditions = Stream.of(keyword, nameKeyword)
                .filter(Objects::nonNull)
                .map(term -> new PolicySearchCondition(escapeLike(term), matchIds, excludeIds, appliedStatuses,
                        categories, today, KEYWORD_MATCH_SIZE + RESULT_SIZE, 0, null, null))
                .toList();
        // 임베딩 응답을 기다리는 동안 같은 스레드에서 제목 검색을 돌려 지연을 숨긴다
        Embedded embedded = embedWithLimit(userId, keyword, () ->
                keywordConditions.stream().flatMap(c -> findKeywordMatches(c).stream()).distinct().toList());
        String vector = PolicyEmbeddingSyncService.toVector(embedded.vector());
        PolicySearchCondition condition = new PolicySearchCondition(
                null,
                matchIds,
                excludeIds,
                appliedStatuses,
                categories,
                today,
                RESULT_SIZE,
                0,
                vector,
                properties.model());
        List<SimilarPolicyRow> rows = policyQueryMapper.findSimilarPolicies(condition);
        // 검색어 단위 판정: 정렬된 1위가 기준이다
        double top = rows.isEmpty() ? 0 : rows.getFirst().distance();
        if (top > properties.noResultDistance()) {
            // 뜻이 먼 검색어여도 제목에 들어 있다는 근거는 따로 있어 제목 검색 결과는 남긴다
            return new AiSearchResponse(List.of(), 0, RESULT_SIZE, 0, false,
                    keywordMatches(embedded.keywordRows(), Set.of()), queryRegion, nameKeyword);
        }
        List<PolicySummaryResponse> items = rows.stream()
                .map(row -> PolicySummaryResponse.from(row.toSummary()))
                .toList();
        Set<Long> shown = items.stream().map(PolicySummaryResponse::id).collect(Collectors.toSet());
        return new AiSearchResponse(items, 0, RESULT_SIZE, items.size(), top > properties.lowRelevanceDistance(),
                keywordMatches(embedded.keywordRows(), shown), queryRegion, nameKeyword);
    }

    // PostgreSQL LIKE의 기본 이스케이프 문자는 백슬래시라, 검색어의 와일드카드를 문자 그대로 찾게 한다
    private static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static List<PolicySummaryResponse> keywordMatches(List<PolicySummaryRow> rows, Set<Long> exclude) {
        return rows.stream()
                .filter(row -> !exclude.contains(row.id()))
                .limit(KEYWORD_MATCH_SIZE)
                .map(PolicySummaryResponse::from)
                .toList();
    }

    // 제목 검색은 덤이라 실패해도 AI 검색은 이어간다. 검색어는 로그에 남기지 않는다
    private List<PolicySummaryRow> findKeywordMatches(PolicySearchCondition condition) {
        try {
            return policyQueryMapper.findKeywordMatches(condition);
        } catch (RuntimeException e) {
            log.warn("AI 검색 제목 검색 실패: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private record Embedded(float[] vector, List<PolicySummaryRow> keywordRows) {
    }

    // 한도는 호출 전에 먼저 잡고 실패하면 돌려준다(동시 요청이 한도를 넘지 못하게). 시간 초과는 돌려주지 않는다
    private Embedded embedWithLimit(long userId, String query, Supplier<List<PolicySummaryRow>> whileWaiting) {
        String today = LocalDate.now(KOREA).format(DateTimeFormatter.BASIC_ISO_DATE);
        String userKey = "ai-search-user:" + userId + ":" + today;
        String serviceKey = "ai-search-all:" + today;
        rateLimiter.reserve(userKey, properties.userDailyLimit(), LIMIT_WINDOW, ErrorCode.AI_SEARCH_USER_LIMIT);
        try {
            rateLimiter.reserve(serviceKey, properties.serviceDailyLimit(), LIMIT_WINDOW, ErrorCode.AI_SEARCH_SERVICE_LIMIT);
        } catch (RuntimeException e) {
            rateLimiter.release(userKey);
            throw e;
        }
        long started = System.nanoTime();
        EmbeddingRequest request = new EmbeddingRequest(List.of(query), PolicyEmbeddingSyncService.options(properties.model()));
        try {
            CompletableFuture<EmbeddingResponse> call = CompletableFuture
                    .supplyAsync(() -> embeddingModel.call(request), EXECUTOR)
                    .orTimeout(properties.timeout().toMillis(), TimeUnit.MILLISECONDS);
            List<PolicySummaryRow> keywordRows = whileWaiting.get();
            float[] vector = call.join().getResult().getOutput();
            log.info("AI 검색: 검색어 {}자, {}ms", query.length(), elapsedMillis(started));
            return new Embedded(vector, keywordRows);
        } catch (RuntimeException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            // 시간 초과는 OpenAI에서 끝까지 처리돼 요금이 나갈 수 있어 횟수를 돌려주지 않는다
            if (!(cause instanceof TimeoutException)) {
                rateLimiter.release(serviceKey);
                rateLimiter.release(userKey);
            }
            log.warn("AI 검색 실패: {}, 검색어 {}자, {}ms", cause.getClass().getSimpleName(), query.length(),
                    elapsedMillis(started));
            throw new BusinessException(ErrorCode.AI_SEARCH_UNAVAILABLE);
        }
    }

    private static long elapsedMillis(long startedNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
    }
}
