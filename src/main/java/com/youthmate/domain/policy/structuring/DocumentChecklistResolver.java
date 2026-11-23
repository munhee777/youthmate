package com.youthmate.domain.policy.structuring;

import com.youthmate.domain.policy.collect.YouthCenterPolicyMapper;
import com.youthmate.domain.policy.entity.DocumentExtraction;
import com.youthmate.domain.policy.entity.PolicyChecklistItem.Spec;
import com.youthmate.domain.policy.enums.ChecklistItemType;
import com.youthmate.domain.policy.enums.ExtractionStatus;
import com.youthmate.domain.policy.repository.DocumentExtractionRepository;
import com.youthmate.domain.policy.structuring.StructuringResult.Document;
import com.youthmate.domain.policy.structuring.StructuringResult.Requirement;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// 제출 서류 원문 → 체크리스트 서류 항목. null이면 규칙 추출기를 쓴다
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentChecklistResolver {

    private static final TypeReference<List<Item>> ITEMS = new TypeReference<>() {
    };

    private final PolicyStructuringClient client;
    private final DocumentExtractionRepository repository;
    private final StructuringProperties properties;
    private final JsonMapper json;

    public Budget newBudget() {
        return new Budget(properties.enabled() ? properties.maxCallsPerRun() : 0);
    }

    // 캐시는 AI가 꺼져 있어도 쓴다. 끄는 순간 규칙 결과로 돌아가 정책 버전이 대량으로 바뀌지 않게
    public List<Spec> resolve(String rawDocuments, Budget budget) {
        String documents = YouthCenterPolicyMapper.text(rawDocuments).orElse(null);
        if (documents == null) {
            return null;
        }
        String hash = sha256(documents);
        Optional<DocumentExtraction> cached = repository.findByTextHash(hash);
        if (cached.isPresent()) {
            return toSpecs(cached.get());
        }
        if (!budget.tryUse()) {
            return null;
        }
        StructuringResult result;
        try {
            result = client.structure(new StructuringInput("", "", null, null, null, documents)).result();
        } catch (RuntimeException e) {
            // 일시 오류는 캐시하지 않고 다음 수집에서 다시 시도한다
            budget.failed++;
            log.warn("서류 AI 분리 실패: {}", e.getClass().getSimpleName());
            return null;
        }
        List<Item> items = accept(documents, result);
        return toSpecs(repository.save(DocumentExtraction.of(hash,
                items == null ? ExtractionStatus.FALLBACK : ExtractionStatus.ACCEPTED,
                json.writeValueAsString(items == null ? List.of() : items), PolicyStructuringClient.MODEL)));
    }

    // 하나라도 원문 근거가 없거나 아무것도 못 찾으면 전부 규칙으로 처리한다. 일부만 버리면 서류가 목록에서 빠진다
    private List<Item> accept(String documents, StructuringResult result) {
        StructuringInput input = new StructuringInput("", "", null, null, null, documents);
        var checked = StructuringValidator.validate(input, result).documents();
        if (checked.isEmpty() || checked.stream().anyMatch(d -> !d.accepted())) {
            return null;
        }
        String source = StructuringValidator.squash(documents);
        return checked.stream().map(d -> toItem(d.document(), source)).toList();
    }

    private static Item toItem(Document d, String squashedSource) {
        String title = StructuringValidator.quoted(d.title(), squashedSource) ? d.title().strip() : d.excerpt().strip();
        if (title.length() > 300) {
            title = title.substring(0, 300);
        }
        String description = StructuringValidator.squash(d.excerpt()).equals(StructuringValidator.squash(title))
                ? null : d.excerpt().strip();
        return new Item(title, description, d.required() != Requirement.OPTIONAL);
    }

    private List<Spec> toSpecs(DocumentExtraction extraction) {
        if (extraction.getStatus() != ExtractionStatus.ACCEPTED) {
            return null;
        }
        return json.readValue(extraction.getItems(), ITEMS).stream()
                .map(i -> new Spec(ChecklistItemType.DOCUMENT, i.title(), i.description(), i.required()))
                .toList();
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    record Item(String title, String description, boolean required) {
    }

    public static final class Budget {

        private int remaining;
        private int used;
        private int failed;

        Budget(int limit) {
            this.remaining = limit;
        }

        boolean tryUse() {
            if (remaining <= 0) {
                return false;
            }
            remaining--;
            used++;
            return true;
        }

        public int used() {
            return used;
        }

        public int failed() {
            return failed;
        }
    }
}
