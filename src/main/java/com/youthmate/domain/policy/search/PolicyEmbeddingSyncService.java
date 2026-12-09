package com.youthmate.domain.policy.search;

import com.openai.errors.BadRequestException;
import com.openai.errors.UnprocessableEntityException;
import com.youthmate.domain.policy.dto.PolicyQueryRows.EmbeddingExcerptRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.EmbeddingSourceRow;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import com.youthmate.domain.policy.repository.PolicyRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

// 정책 동기화 뒤에 글이 바뀐 정책만 임베딩한다. 정책 버전 해시·판정과는 무관하다
@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyEmbeddingSyncService {

    private final EmbeddingModel embeddingModel;
    private final PolicyQueryMapper policyQueryMapper;
    private final PolicyRepository policyRepository;
    private final AiSearchProperties properties;
    private final TransactionTemplate transaction;

    private record Pending(long policyId, String text, String hash) {
    }

    // 보관된 정책의 행은 지우지 않는다(검색이 보관 정책을 거르고, 다시 공개되면 그대로 쓴다)
    public int sync() {
        if (!properties.enabled()) {
            return 0;
        }
        Map<Long, List<String>> excerpts = policyQueryMapper.findEmbeddingExcerpts().stream()
                .collect(Collectors.groupingBy(EmbeddingExcerptRow::policyId,
                        Collectors.mapping(EmbeddingExcerptRow::sourceExcerpt, Collectors.toList())));
        List<Pending> pending = new ArrayList<>();
        for (EmbeddingSourceRow row : policyQueryMapper.findEmbeddingSources()) {
            String text = EmbeddingText.build(row.title(), row.agencyName(), row.description(), row.supportContent(),
                    excerpts.getOrDefault(row.policyId(), List.of()));
            String hash = EmbeddingText.hash(properties.model(), text);
            if (!hash.equals(row.textHash())) {
                pending.add(new Pending(row.policyId(), text, hash));
            }
        }

        List<Pending> targets = pending.subList(0, Math.min(pending.size(), properties.maxTextsPerRun()));
        int saved = 0;
        for (int from = 0; from < targets.size(); from += properties.batchSize()) {
            List<Pending> batch = targets.subList(from, Math.min(from + properties.batchSize(), targets.size()));
            List<Embedding> results;
            try {
                results = embeddingModel.call(new EmbeddingRequest(batch.stream().map(Pending::text).toList(),
                        options(properties.model()))).getResults();
                if (results.size() != batch.size()) {
                    throw new IllegalStateException("응답 개수 불일치");
                }
            } catch (RuntimeException e) {
                // 메시지에 키가 섞일 수 있어 종류만 남긴다
                if (skippable(e)) {
                    log.warn("정책 임베딩 묶음 건너뜀({}건): {}", batch.size(), e.getClass().getSimpleName());
                    continue;
                }
                log.warn("정책 임베딩 실패, 이번 실행 중단: {}", e.getClass().getSimpleName());
                break;
            }
            transaction.executeWithoutResult(status -> {
                for (int i = 0; i < batch.size(); i++) {
                    Pending p = batch.get(i);
                    policyRepository.upsertEmbedding(p.policyId(), p.hash(), properties.model(),
                            toVector(results.get(i).getOutput()));
                }
            });
            saved += batch.size();
        }
        log.info("정책 임베딩: 바뀐 정책 {}건 중 {}건 저장", pending.size(), saved);
        return saved;
    }

    // 요청 내용이 잘못된 400·422는 다시 보내도 같아서 그 묶음만 건너뛴다. 인증·권한·과금(429)·모델 설정(404)·일시 오류는 다음 묶음도 같이 실패하므로 멈춘다
    static boolean skippable(RuntimeException e) {
        return e instanceof BadRequestException || e instanceof UnprocessableEntityException;
    }

    static EmbeddingOptions options(String model) {
        return EmbeddingOptions.builder().model(model).build();
    }

    static String toVector(float[] values) {
        StringBuilder sb = new StringBuilder(values.length * 12).append('[');
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values[i]);
        }
        return sb.append(']').toString();
    }
}
