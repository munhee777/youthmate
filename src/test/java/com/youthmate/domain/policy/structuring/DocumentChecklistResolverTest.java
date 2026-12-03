package com.youthmate.domain.policy.structuring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.youthmate.domain.policy.entity.PolicyChecklistItem.Spec;
import com.youthmate.domain.policy.enums.ExtractionStatus;
import com.youthmate.domain.policy.repository.DocumentExtractionRepository;
import com.youthmate.domain.policy.structuring.PolicyStructuringClient.Response;
import com.youthmate.domain.policy.structuring.PolicyStructuringClient.TokenUsage;
import com.youthmate.domain.policy.structuring.StructuringResult.Document;
import com.youthmate.domain.policy.structuring.StructuringResult.Requirement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"youthmate.structuring.enabled=true", "youthmate.structuring.max-calls-per-run=5"})
@Transactional
class DocumentChecklistResolverTest {

    @Autowired DocumentChecklistResolver resolver;
    @Autowired DocumentExtractionRepository repository;
    @MockitoBean PolicyStructuringClient client;

    // 로컬 DB의 실제 캐시와 겹치지 않게 실행마다 다른 원문을 쓴다
    private final String documents = "· 신청서 1부\n· 재학생 -> 재학증명서 " + UUID.randomUUID();

    @Test
    void 검증을_통과하면_캐시하고_같은_원문은_다시_부르지_않는다() {
        answer(new Document("신청서", "신청서 1부", Requirement.REQUIRED),
                new Document("재학증명서", "재학생 -> 재학증명서", Requirement.OPTIONAL));
        var budget = resolver.newBudget();

        List<Spec> first = resolver.resolve(documents, budget);
        List<Spec> second = resolver.resolve(documents, budget);

        assertThat(first).extracting(Spec::title, Spec::description, Spec::required).containsExactly(
                org.assertj.core.groups.Tuple.tuple("신청서", "신청서 1부", true),
                org.assertj.core.groups.Tuple.tuple("재학증명서", "재학생 -> 재학증명서", false));
        assertThat(second).isEqualTo(first);
        assertThat(budget.used()).isEqualTo(1);
        verify(client, times(1)).structure(any());
    }

    @Test
    void 원문에_없는_서류가_하나라도_있으면_규칙으로_두고_그_결정도_캐시한다() {
        answer(new Document("신청서", "신청서 1부", Requirement.REQUIRED),
                new Document("가족관계증명서", "가족관계증명서", Requirement.REQUIRED));
        var budget = resolver.newBudget();

        assertThat(resolver.resolve(documents, budget)).isNull();
        assertThat(resolver.resolve(documents, budget)).isNull();
        verify(client, times(1)).structure(any());
        assertThat(repository.findAll()).anyMatch(e -> e.getStatus() == ExtractionStatus.FALLBACK);
    }

    @Test
    void 호출_실패는_캐시하지_않고_한도를_넘으면_부르지_않는다() {
        given(client.structure(any())).willThrow(new IllegalStateException("timeout"));
        var budget = resolver.newBudget();
        long cached = repository.count();

        assertThat(resolver.resolve(documents, budget)).isNull();
        assertThat(budget.failed()).isEqualTo(1);
        // 로컬 DB에 실제 캐시가 있어도 흔들리지 않게 저장된 행 수로 확인한다
        assertThat(repository.count()).isEqualTo(cached);

        var empty = new DocumentChecklistResolver.Budget(0);
        assertThat(resolver.resolve(documents + "x", empty)).isNull();
        verify(client, times(1)).structure(any());
    }

    @Test
    void 서류_원문이_없으면_부르지_않는다() {
        assertThat(resolver.resolve("해당 없음", resolver.newBudget())).isNull();
        verifyNoInteractions(client);
    }

    private void answer(Document... docs) {
        given(client.structure(any())).willReturn(new Response(
                new StructuringResult(List.of(), List.of(docs)), new TokenUsage(0, 0, 0)));
    }
}
