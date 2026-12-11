package com.youthmate.domain.policy.search;

import com.youthmate.domain.policy.dto.AiSearchResponse;
import com.youthmate.domain.policy.dto.PolicySearchCondition;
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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.stereotype.Service;

// 검색어를 임베딩해 정책 벡터와 거리순으로 찾는다. 검색어는 개인정보일 수 있어 로그에는 길이와 시간만 남긴다
@Slf4j
@Service
@RequiredArgsConstructor
public class AiSearchService {

    static final int RESULT_SIZE = 20;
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
                                     List<PolicyCategory> categories) {
        if (!properties.enabled()) {
            throw new BusinessException(ErrorCode.AI_SEARCH_UNAVAILABLE);
        }
        if (!aiConsentService.isAgreed(userId)) {
            throw new BusinessException(ErrorCode.AI_CONSENT_REQUIRED);
        }
        RegionFilter region = regionCode == null || regionCode.isBlank() ? null : regionService.resolveFilter(regionCode);
        String vector = PolicyEmbeddingSyncService.toVector(embedWithLimit(userId, query.strip()));
        PolicySearchCondition condition = new PolicySearchCondition(
                null,
                region == null ? null : region.matchIds(),
                region == null ? null : region.excludeIds(),
                statuses,
                categories,
                LocalDate.now(KOREA),
                RESULT_SIZE,
                0,
                vector,
                properties.model());
        List<SimilarPolicyRow> rows = policyQueryMapper.findSimilarPolicies(condition);
        // 검색어 단위 판정: 정렬된 1위가 기준이다
        double top = rows.isEmpty() ? 0 : rows.getFirst().distance();
        if (top > properties.noResultDistance()) {
            return new AiSearchResponse(List.of(), 0, RESULT_SIZE, 0, false);
        }
        List<PolicySummaryResponse> items = rows.stream()
                .map(row -> PolicySummaryResponse.from(row.toSummary()))
                .toList();
        return new AiSearchResponse(items, 0, RESULT_SIZE, items.size(), top > properties.lowRelevanceDistance());
    }

    // 한도는 호출 전에 먼저 잡고 실패하면 돌려준다(동시 요청이 한도를 넘지 못하게). 시간 초과는 돌려주지 않는다
    private float[] embedWithLimit(long userId, String query) {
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
            float[] vector = CompletableFuture.supplyAsync(() -> embeddingModel.call(request), EXECUTOR)
                    .orTimeout(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)
                    .join()
                    .getResult()
                    .getOutput();
            log.info("AI 검색: 검색어 {}자, {}ms", query.length(), elapsedMillis(started));
            return vector;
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
