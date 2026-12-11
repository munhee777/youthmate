package com.youthmate.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.youthmate.domain.eligibility.entity.ConditionQuestionText;
import com.youthmate.domain.eligibility.repository.ConditionQuestionTextRepository;
import com.youthmate.domain.eligibility.repository.EligibilityQueryMapper;
import com.youthmate.domain.policy.enums.ExtractionStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.annotation.Transactional;

// 유료 호출 없이 가짜 클라이언트와 가짜 조회로 돌린다. 저장은 실제 DB(테스트가 끝나면 되돌림)
@SpringBootTest
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ConditionQuestionTextSyncServiceTest {

    @Autowired ConditionQuestionTextRepository repository;

    private final EligibilityQueryMapper mapper = mock(EligibilityQueryMapper.class);
    private final ConditionQuestionTextClient client = mock(ConditionQuestionTextClient.class);
    // 로컬 DB의 실제 캐시와 겹치지 않게 실행마다 다른 원문을 쓴다
    private final String suffix = UUID.randomUUID().toString();
    private final String general = "추가 자격: 만 19세 이상 39세 이하이며 " + suffix + " " + "무주택 청년 ".repeat(15);

    private ConditionQuestionTextSyncService service(boolean enabled, int max) {
        given(client.model()).willReturn("test-model");
        return new ConditionQuestionTextSyncService(mapper, repository, client,
                new ConditionQuestionTextProperties(enabled, max, "test-model"));
    }

    @Test
    void 일반이고_긴_원문만_부르고_같은_원문은_다시_부르지_않는다() {
        String exclusion = "참여 제외 대상: " + suffix + " " + "재학생 ".repeat(40);
        String sensitive = "추가 자격: 장애인 " + suffix + " " + "청년 ".repeat(40);
        String shortText = "추가 자격: 무주택 청년 " + suffix;
        given(mapper.findOtherExcerpts()).willReturn(List.of(general, exclusion, sensitive, shortText));
        given(client.rewrite(anyString())).willReturn("1. 만 19세 이상 39세 이하이에요");
        var service = service(true, 10);

        assertThat(service.sync()).isEqualTo(1);
        assertThat(service.sync()).isZero();

        verify(client, times(1)).rewrite(general);
        ConditionQuestionText saved = repository
                .findByTextHashInAndStatus(List.of(ConditionQuestions.hash(general)), ExtractionStatus.ACCEPTED).getFirst();
        assertThat(saved.getDisplayText()).isEqualTo("1. 만 19세 이상 39세 이하이에요");
        assertThat(saved.getModel()).isEqualTo("test-model");
        assertThat(saved.getPromptVersion()).isEqualTo(ConditionQuestionTextClient.PROMPT_VERSION);
    }

    @Test
    void 일시_오류는_저장하지_않고_연달아_실패하면_멈춘다() {
        List<String> texts = List.of(general + "1", general + "2", general + "3", general + "4");
        given(mapper.findOtherExcerpts()).willReturn(texts);
        given(client.rewrite(anyString())).willThrow(new IllegalStateException("timeout"));
        long before = repository.count();

        assertThat(service(true, 10).sync()).isZero();

        verify(client, times(3)).rewrite(anyString());
        assertThat(repository.count()).isEqualTo(before);
    }

    @Test
    void 빈_출력과_1000자_초과는_FALLBACK으로_캐시한다() {
        String empty = general + "a";
        String nothing = general + "b";
        String tooLong = general + "c";
        given(mapper.findOtherExcerpts()).willReturn(List.of(empty, nothing, tooLong));
        given(client.rewrite(empty)).willReturn("  ");
        given(client.rewrite(nothing)).willReturn(null);
        given(client.rewrite(tooLong)).willReturn("가".repeat(1001));
        var service = service(true, 10);

        assertThat(service.sync()).isZero();
        assertThat(service.sync()).isZero();

        verify(client, times(3)).rewrite(anyString());
        assertThat(repository.findByTextHashInAndStatus(
                List.of(ConditionQuestions.hash(empty), ConditionQuestions.hash(nothing), ConditionQuestions.hash(tooLong)),
                ExtractionStatus.FALLBACK)).hasSize(3);
    }

    @Test
    void 규칙을_어긴_결과도_저장하고_로그에는_원문과_결과를_남기지_않는다(CapturedOutput output) {
        String violating = general + "v";
        String result = "아무 숫자도 없는 쉬운 말 BODY-MARKER";
        given(mapper.findOtherExcerpts()).willReturn(List.of(violating));
        given(client.rewrite(violating)).willReturn(result);

        assertThat(service(true, 10).sync()).isEqualTo(1);

        assertThat(repository.findByTextHashInAndStatus(List.of(ConditionQuestions.hash(violating)),
                ExtractionStatus.ACCEPTED)).hasSize(1);
        assertThat(output.getAll()).contains("규칙 위반").contains("NUMBER").contains("LENGTH")
                .doesNotContain("BODY-MARKER").doesNotContain("무주택 청년");
    }

    @Test
    void 실행당_상한을_지키고_꺼져_있으면_부르지_않는다() {
        given(mapper.findOtherExcerpts()).willReturn(List.of(general + "1", general + "2", general + "3"));
        given(client.rewrite(anyString())).willReturn("만 19세 이상 39세 이하");

        assertThat(service(true, 2).sync()).isEqualTo(2);
        verify(client, times(2)).rewrite(anyString());

        var off = new ConditionQuestionTextSyncService(mapper, repository, client,
                new ConditionQuestionTextProperties(false, 10, "test-model"));
        assertThat(off.sync()).isZero();
        verify(client, times(2)).rewrite(anyString());
        verify(client, never()).rewrite(general + "3");
    }

    @Test
    void 저장_중_해시_중복이_나도_그_원문만_건너뛰고_계속한다() {
        String first = general + "d1";
        String second = general + "d2";
        given(mapper.findOtherExcerpts()).willReturn(List.of(first, second));
        given(client.rewrite(anyString())).willReturn("만 19세 이상 39세 이하");
        var repo = mock(ConditionQuestionTextRepository.class);
        given(repo.findAllTextHashes()).willReturn(java.util.Set.of());
        given(repo.save(org.mockito.ArgumentMatchers.any()))
                .willThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate"))
                .willAnswer(i -> i.getArgument(0));
        given(client.model()).willReturn("test-model");

        int saved = new ConditionQuestionTextSyncService(mapper, repo, client,
                new ConditionQuestionTextProperties(true, 10, "test-model")).sync();

        assertThat(saved).isEqualTo(1);
        verify(client, times(2)).rewrite(anyString());
        verify(repo, times(2)).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 규칙_위반_판정은_숫자_부정어_길이를_본다() {
        assertThat(ConditionQuestionTextSyncService.violations("만 19세 이상 재학생 제외", "만 19세 이상 재학생 제외")).isEmpty();
        assertThat(ConditionQuestionTextSyncService.violations("만 19세 이상 재학생 제외", "만 20세 이상 재학생 제외"))
                .containsExactly("NUMBER");
        assertThat(ConditionQuestionTextSyncService.violations("만 19세 이상 재학생 제외", "만 19세 이상 재학생"))
                .containsExactly("NEGATION");
    }
}
