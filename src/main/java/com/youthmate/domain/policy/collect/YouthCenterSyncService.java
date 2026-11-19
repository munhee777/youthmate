package com.youthmate.domain.policy.collect;

import com.youthmate.domain.region.service.RegionService;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class YouthCenterSyncService {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(2);

    private final YouthCenterClient client;
    private final YouthCenterPolicyWriter writer;
    private final RegionService regionService;
    private final YouthCenterProperties properties;

    public SyncResult sync() {
        Instant now = Instant.now();
        Map<String, Long> regionIds = regionService.findAllIdsByCode();
        Map<YouthCenterPolicyWriter.Outcome, Integer> counts = new EnumMap<>(YouthCenterPolicyWriter.Outcome.class);
        int failures = 0;
        int fetched = 0;
        int total;
        int page = 1;
        YouthCenterClient.Page result;
        do {
            result = fetchWithRetry(page++);
            total = result.totalCount();
            for (YouthCenterClient.Item item : result.items()) {
                try {
                    counts.merge(writer.upsert(item, regionIds, now), 1, Integer::sum);
                } catch (RuntimeException e) {
                    failures++;
                    log.warn("온통청년 정책 저장 실패 plcyNo={}", item.policy().plcyNo(), e);
                }
            }
            fetched += result.items().size();
        } while (fetched < total && !result.items().isEmpty());

        // 빠진 페이지나 저장 실패가 있으면 "사라짐"을 판단할 수 없으므로 보관하지 않는다
        boolean complete = fetched == total && failures == 0;
        int archived = complete
                ? writer.archiveNotSeenSince(now.minus(properties.sync().archiveAfter()), now)
                : 0;
        SyncResult syncResult = new SyncResult(total, fetched, counts.getOrDefault(YouthCenterPolicyWriter.Outcome.CREATED, 0),
                counts.getOrDefault(YouthCenterPolicyWriter.Outcome.VERSIONED, 0),
                counts.getOrDefault(YouthCenterPolicyWriter.Outcome.UNCHANGED, 0), failures, complete, archived);
        log.info("온통청년 동기화 완료 {}", syncResult);
        return syncResult;
    }

    // 온통청년 서버가 간헐적으로 500을 돌려줘 페이지 단위로 몇 번 다시 시도한다
    private YouthCenterClient.Page fetchWithRetry(int page) {
        for (int attempt = 1; ; attempt++) {
            try {
                return client.fetch(page);
            } catch (YouthCenterException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                log.warn("온통청년 페이지 재시도 {}/{}: {}", attempt, MAX_ATTEMPTS, e.getMessage());
                sleep(RETRY_DELAY.multipliedBy(attempt));
            }
        }
    }

    private static void sleep(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new YouthCenterException("온통청년 동기화가 중단되었습니다.");
        }
    }

    public record SyncResult(int total, int fetched, int created, int versioned, int unchanged, int failed,
                             boolean complete, int archived) {
    }
}
