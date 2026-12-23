package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.repository.PolicyVersionRepository;
import com.youthmate.domain.policy.repository.PolicyVersionRepository.LinkCandidate;
import com.youthmate.domain.policy.structuring.DocumentChecklistResolver;
import com.youthmate.domain.region.service.RegionService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Slf4j
@Service
@RequiredArgsConstructor
public class Gov24SyncService {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(2);

    private final Gov24Client client;
    private final Gov24PolicyMapper mapper;
    private final CollectedPolicyWriter writer;
    private final RegionService regionService;
    private final PolicyVersionRepository versionRepository;
    private final DocumentChecklistResolver documentResolver;
    private final Gov24Properties properties;
    private final JsonMapper jsonMapper;

    public SyncResult sync() {
        Instant now = Instant.now();
        Fetched list = fetchAll("serviceList");
        Fetched detailList = fetchAll("serviceDetail");
        Fetched conditionList = fetchAll("supportConditions");
        Map<String, JsonNode> details = byId(detailList.items());
        Map<String, JsonNode> conditions = byId(conditionList.items());
        Map<String, Long> regionIds = regionService.findAllIdsByCode();
        Map<String, String> regionCodesByName = regionService.findCodesByFullName();
        Map<String, List<LinkCandidate>> candidates = versionRepository.findYouthCenterLinkCandidates().stream()
                .collect(Collectors.groupingBy(c -> Gov24PolicyMapper.normalize(c.title())));

        Map<CollectedPolicyWriter.Outcome, Integer> counts = new EnumMap<>(CollectedPolicyWriter.Outcome.class);
        DocumentChecklistResolver.Budget budget = documentResolver.newBudget();
        int targets = 0;
        int failures = 0;
        for (JsonNode item : list.items()) {
            String id = item.path("서비스ID").asString();
            // 덜 받은 응답을 "조건·서류 없음"으로 저장하면 기존 조건이 사라지므로 다음 동기화로 미룬다
            if ((!detailList.complete() && !details.containsKey(id))
                    || (!conditionList.complete() && !conditions.containsKey(id))) {
                failures++;
                continue;
            }
            JsonNode condition = conditions.getOrDefault(id, jsonMapper.createObjectNode());
            if (!Gov24PolicyMapper.isYouthTarget(item, condition)) {
                continue;
            }
            targets++;
            try {
                var service = new Gov24PolicyMapper.Service(item, details.get(id), condition);
                // AI 호출은 정책 저장 트랜잭션 밖에서 해 응답을 기다리는 동안 DB 커넥션을 잡지 않는다
                String documents = service.detail() == null ? null : service.detail().path("구비서류").asString(null);
                PolicySnapshot snapshot = mapper.map(service, regionCodesByName, documentResolver.resolve(documents, budget));
                counts.merge(writer.upsert(SourceCode.GOV24, snapshot, rawJson(service), regionIds, now,
                        linkTarget(item, candidates)), 1, Integer::sum);
            } catch (RuntimeException e) {
                failures++;
                log.warn("정부24 서비스 저장 실패 서비스ID={}", id, e);
            }
        }

        if (!detailList.complete() || !conditionList.complete()) {
            log.warn("정부24 응답이 덜 왔습니다. 상세 {}/{}, 자격 조건 {}/{}", detailList.items().size(), detailList.total(),
                    conditionList.items().size(), conditionList.total());
        }

        // 빠진 페이지나 저장 실패가 있으면 "사라짐"을 판단할 수 없으므로 보관하지 않는다
        boolean complete = list.complete() && failures == 0;
        int archived = complete
                ? writer.archiveNotSeenSince(SourceCode.GOV24, now.minus(properties.sync().archiveAfter()), now)
                : 0;
        SyncResult result = new SyncResult(list.total(), targets,
                counts.getOrDefault(CollectedPolicyWriter.Outcome.CREATED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.VERSIONED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.UNCHANGED, 0),
                counts.getOrDefault(CollectedPolicyWriter.Outcome.LINKED, 0), failures, complete, archived);
        log.info("정부24 동기화 완료 {} (서류 AI 호출 {}회, 실패 {}회)", result, budget.used(), budget.failed());
        return result;
    }

    // 결정 3(14.1): 정규화한 제목이 같고 온통청년 기관명이 정부24 소관기관명으로 시작할 때만 연결. 후보가 여럿이면 연결하지 않는다
    private static Long linkTarget(JsonNode item, Map<String, List<LinkCandidate>> candidates) {
        String agency = Gov24PolicyMapper.normalize(item.path("소관기관명").asString(""));
        if (agency.isEmpty()) {
            return null;
        }
        List<LinkCandidate> matches = candidates
                .getOrDefault(Gov24PolicyMapper.normalize(item.path("서비스명").asString("")), List.of()).stream()
                .filter(c -> Gov24PolicyMapper.normalize(c.agencyName()).startsWith(agency))
                .toList();
        return matches.size() == 1 ? matches.get(0).policyId() : null;
    }

    private String rawJson(Gov24PolicyMapper.Service service) {
        ObjectNode raw = jsonMapper.createObjectNode();
        raw.set("serviceList", service.list());
        raw.set("serviceDetail", service.detail());
        raw.set("supportConditions", service.conditions());
        return jsonMapper.writeValueAsString(raw);
    }

    private static Map<String, JsonNode> byId(List<JsonNode> nodes) {
        return nodes.stream().collect(Collectors.toMap(n -> n.path("서비스ID").asString(), Function.identity(),
                (a, b) -> a));
    }

    private record Fetched(int total, List<JsonNode> items, boolean complete) {
    }

    private Fetched fetchAll(String path) {
        List<JsonNode> all = new ArrayList<>();
        int page = 1;
        Gov24Client.Page result;
        do {
            result = fetchWithRetry(path, page++);
            all.addAll(result.items());
        } while (!result.items().isEmpty() && all.size() < result.totalCount());
        return new Fetched(result.totalCount(), all, all.size() == result.totalCount());
    }

    private Gov24Client.Page fetchWithRetry(String path, int page) {
        for (int attempt = 1; ; attempt++) {
            try {
                return client.fetch(path, page, properties.pageSize());
            } catch (IllegalStateException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                log.warn("정부24 페이지 재시도 {}/{}: {}", attempt, MAX_ATTEMPTS, e.getMessage());
                try {
                    Thread.sleep(RETRY_DELAY.multipliedBy(attempt));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("정부24 동기화가 중단되었습니다.");
                }
            }
        }
    }

    public record SyncResult(int total, int targets, int created, int versioned, int unchanged, int linked,
                             int failed, boolean complete, int archived) {
    }
}
