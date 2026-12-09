package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.collect.BokjiroClient.Kind;
import com.youthmate.domain.policy.collect.BokjiroXml.Entry;
import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.repository.PolicyVersionRepository;
import com.youthmate.domain.policy.repository.PolicyVersionRepository.LinkCandidate;
import com.youthmate.domain.region.service.RegionService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

// 이름에 "청년"이 든 복지로 서비스만 수집한다(14.1 복지로 수집 범위)
@Slf4j
@Service
@RequiredArgsConstructor
public class BokjiroSyncService {

    static final String KEYWORD = "청년";
    // 지자체 목록은 절반쯤 응답 없이 멈추고(성공은 1초 안), 실패가 몰려 나와서 짧은 제한으로 여러 번 시도한다
    private static final int MAX_ATTEMPTS = 6;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(2);

    private final BokjiroClient client;
    private final BokjiroPolicyMapper mapper;
    private final CollectedPolicyWriter writer;
    private final RegionService regionService;
    private final PolicyVersionRepository versionRepository;
    private final BokjiroProperties properties;
    private final JsonMapper jsonMapper;

    public SyncResult sync() {
        Instant now = Instant.now();
        Map<String, Long> regionIds = regionService.findAllIdsByCode();
        Map<String, String> regionCodesByName = regionService.findCodesByFullName();
        Map<String, List<LinkCandidate>> candidates = versionRepository.findLinkCandidates().stream()
                .collect(Collectors.groupingBy(c -> Gov24PolicyMapper.normalize(c.title())));

        Map<CollectedPolicyWriter.Outcome, Integer> counts = new EnumMap<>(CollectedPolicyWriter.Outcome.class);
        int total = 0;
        int targets = 0;
        int failures = 0;
        boolean complete = true;
        for (Kind kind : Kind.values()) {
            Fetched fetched = fetchAll(kind);
            complete &= fetched.complete();
            total += fetched.total();
            for (Entry item : fetched.items()) {
                String name = item.get("servNm");
                if (name == null || !name.contains(KEYWORD)) {
                    continue;
                }
                targets++;
                String id = item.get("servId");
                try {
                    Entry detail = withRetry("상세 " + id, () -> client.detail(kind, id));
                    PolicySnapshot snapshot = mapper.map(kind, item, detail, regionCodesByName);
                    counts.merge(writer.upsert(SourceCode.BOKJIRO, snapshot, rawJson(kind, item, detail), regionIds, now,
                            linkTarget(kind, item, candidates)), 1, Integer::sum);
                } catch (RuntimeException e) {
                    failures++;
                    log.warn("복지로 서비스 저장 실패 서비스ID={}: {}", id, e.getMessage());
                }
            }
        }

        // 빠진 페이지나 저장 실패가 있으면 "사라짐"을 판단할 수 없으므로 보관하지 않는다
        complete &= failures == 0;
        int archived = complete
                ? writer.archiveNotSeenSince(SourceCode.BOKJIRO, now.minus(properties.sync().archiveAfter()), now)
                : 0;
        SyncResult result = new SyncResult(total, targets,
                counts.getOrDefault(CollectedPolicyWriter.Outcome.CREATED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.VERSIONED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.UNCHANGED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.LINKED, 0), failures, complete, archived);
        log.info("복지로 동기화 완료 {}", result);
        return result;
    }

    // 제목이 같고 기관이 맞을 때만 기존 정책의 추가 출처로 붙인다. 후보가 여럿이면 붙이지 않는다
    static Long linkTarget(Kind kind, Entry item, Map<String, List<LinkCandidate>> candidates) {
        String place = kind == Kind.CENTRAL ? firstWord(item.get("jurMnofNm")) : item.get("sggNm");
        String key = Gov24PolicyMapper.normalize(place);
        if (key.isEmpty()) {
            return null;
        }
        List<LinkCandidate> matches = candidates
                .getOrDefault(Gov24PolicyMapper.normalize(item.get("servNm")), List.of()).stream()
                .filter(c -> Gov24PolicyMapper.normalize(c.agencyName()).contains(key))
                .toList();
        return matches.size() == 1 ? matches.get(0).policyId() : null;
    }

    private static String firstWord(String agency) {
        return agency == null ? null : agency.strip().split("\\s+")[0];
    }

    private String rawJson(Kind kind, Entry item, Entry detail) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("kind", kind.name());
        raw.put("list", item);
        raw.put("detail", detail);
        return jsonMapper.writeValueAsString(raw);
    }

    private record Fetched(int total, List<Entry> items, boolean complete) {
    }

    private Fetched fetchAll(Kind kind) {
        List<Entry> all = new ArrayList<>();
        int page = 1;
        int total;
        BokjiroClient.Page result;
        do {
            int current = page++;
            result = withRetry(kind + " 목록 " + current, () -> client.list(kind, KEYWORD, current, properties.pageSize()));
            all.addAll(result.items());
            total = result.totalCount();
        } while (!result.items().isEmpty() && all.size() < total);
        return new Fetched(total, all, all.size() == total);
    }

    private <T> T withRetry(String what, Supplier<T> call) {
        for (int attempt = 1; ; attempt++) {
            try {
                return call.get();
            } catch (IllegalStateException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                log.warn("복지로 재시도 {}/{} ({}): {}", attempt, MAX_ATTEMPTS, what, e.getMessage());
                try {
                    Thread.sleep(RETRY_DELAY.multipliedBy(attempt));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("복지로 동기화가 중단되었습니다.");
                }
            }
        }
    }

    public record SyncResult(int total, int targets, int created, int versioned, int unchanged, int linked,
                             int failed, boolean complete, int archived) {
    }
}
