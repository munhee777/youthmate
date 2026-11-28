package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.structuring.DocumentChecklistResolver;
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
    private final YouthCenterPolicyMapper mapper;
    private final CollectedPolicyWriter writer;
    private final RegionService regionService;
    private final YouthCenterProperties properties;
    private final DocumentChecklistResolver documentResolver;

    public SyncResult sync() {
        Instant now = Instant.now();
        Map<String, Long> regionIds = regionService.findAllIdsByCode();
        Map<CollectedPolicyWriter.Outcome, Integer> counts = new EnumMap<>(CollectedPolicyWriter.Outcome.class);
        int failures = 0;
        int fetched = 0;
        int total;
        int page = 1;
        DocumentChecklistResolver.Budget budget = documentResolver.newBudget();
        YouthCenterClient.Page result;
        do {
            result = fetchWithRetry(page++);
            total = result.totalCount();
            for (YouthCenterClient.Item item : result.items()) {
                try {
                    // AI 호출은 정책 저장 트랜잭션 밖에서 해 응답을 기다리는 동안 DB 커넥션을 잡지 않는다
                    var aiDocuments = documentResolver.resolve(item.policy().sbmsnDcmntCn(), budget);
                    PolicySnapshot snapshot = mapper.map(item.policy(), regionIds.keySet(), aiDocuments);
                    counts.merge(writer.upsert(SourceCode.YOUTH_CENTER, snapshot, item.rawJson(), regionIds, now, null),
                            1, Integer::sum);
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
                ? writer.archiveNotSeenSince(SourceCode.YOUTH_CENTER, now.minus(properties.sync().archiveAfter()), now)
                : 0;
        SyncResult syncResult = new SyncResult(total, fetched, counts.getOrDefault(CollectedPolicyWriter.Outcome.CREATED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.VERSIONED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.UNCHANGED, 0), failures, complete, archived);
        log.info("온통청년 동기화 완료 {} (서류 AI 호출 {}회, 실패 {}회)", syncResult, budget.used(), budget.failed());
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
