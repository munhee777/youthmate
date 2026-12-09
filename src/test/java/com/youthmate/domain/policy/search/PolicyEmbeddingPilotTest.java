package com.youthmate.domain.policy.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.dto.PolicyQueryRows.EmbeddingExcerptRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.EmbeddingSourceRow;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// 유료 API를 부른다. AI_PILOT=true일 때만 실행되고 DB에는 쓰지 않는다
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "AI_PILOT", matches = "true")
class PolicyEmbeddingPilotTest {

    private static final int SAMPLE = 20;
    private static final double USD_PER_MILLION = 0.02;

    @Autowired EmbeddingModel embeddingModel;
    @Autowired PolicyQueryMapper policyQueryMapper;
    @Autowired AiSearchProperties properties;

    @Test
    void 현재_정책_20건을_임베딩해_토큰_수와_글자_수를_출력한다() {
        Map<Long, List<String>> excerpts = policyQueryMapper.findEmbeddingExcerpts().stream()
                .collect(Collectors.groupingBy(EmbeddingExcerptRow::policyId,
                        Collectors.mapping(EmbeddingExcerptRow::sourceExcerpt, Collectors.toList())));
        List<EmbeddingSourceRow> rows = policyQueryMapper.findEmbeddingSources().stream().limit(SAMPLE).toList();
        List<String> texts = rows.stream()
                .map(r -> EmbeddingText.build(r.title(), r.agencyName(), r.description(), r.supportContent(),
                        excerpts.getOrDefault(r.policyId(), List.of())))
                .toList();

        EmbeddingResponse response = embeddingModel.call(
                new EmbeddingRequest(texts, PolicyEmbeddingSyncService.options(properties.model())));

        int chars = texts.stream().mapToInt(String::length).sum();
        int tokens = response.getMetadata().getUsage().getPromptTokens();
        System.out.printf("model=%s, texts=%d, chars=%d (avg %d, max %d), promptTokens=%d, dims=%d, usd=%.6f%n",
                response.getMetadata().getModel(), texts.size(), chars, chars / Math.max(1, texts.size()),
                texts.stream().mapToInt(String::length).max().orElse(0), tokens,
                response.getResults().getFirst().getOutput().length, tokens * USD_PER_MILLION / 1_000_000);

        assertThat(response.getResults()).hasSize(texts.size());
        assertThat(response.getResults().getFirst().getOutput()).hasSize(1536);
    }
}
