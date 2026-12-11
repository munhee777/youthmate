package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.youthmate.domain.eligibility.service.ConditionQuestionTextSyncService;
import com.youthmate.domain.policy.search.AiSearchProperties;
import com.youthmate.domain.policy.search.PolicyEmbeddingSyncService;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

@SpringBootTest
class PolicySyncJobTest {

    private static final String LOCK = "lock:policy-sync";

    @Autowired StringRedisTemplate redis;
    @Autowired YouthCenterProperties youthCenterProperties;
    @Autowired Gov24Properties gov24Properties;
    @Autowired BokjiroProperties bokjiroProperties;

    @AfterEach
    void tearDown() {
        redis.delete(LOCK);
    }

    @Test
    void 다른_인스턴스가_잠금을_잡고_있으면_건너뛰고_끝나면_자기_잠금만_푼다() {
        YouthCenterSyncService youthCenter = mock(YouthCenterSyncService.class);
        Gov24SyncService gov24 = mock(Gov24SyncService.class);
        BokjiroSyncService bokjiro = mock(BokjiroSyncService.class);
        PolicySyncJob job = new PolicySyncJob(youthCenter, gov24, bokjiro, mock(PolicyEmbeddingSyncService.class),
                mock(ConditionQuestionTextSyncService.class),
                youthCenterProperties, gov24Properties, bokjiroProperties, aiSearch(false), redis);

        redis.opsForValue().set(LOCK, "other-instance", Duration.ofMinutes(1));
        job.runExclusively(true, true, true);
        verify(youthCenter, never()).sync();
        verify(gov24, never()).sync();
        verify(bokjiro, never()).sync();
        assertThat(redis.opsForValue().get(LOCK)).isEqualTo("other-instance");

        redis.delete(LOCK);
        when(youthCenter.sync()).thenThrow(new YouthCenterException("호출 실패"));
        when(gov24.sync()).thenThrow(new IllegalStateException("호출 실패"));
        job.runExclusively(true, true, true);
        // 앞 출처가 실패해도 다음 출처는 순서대로 수집한다
        InOrder order = inOrder(youthCenter, gov24, bokjiro);
        order.verify(youthCenter).sync();
        order.verify(gov24).sync();
        order.verify(bokjiro).sync();
        assertThat(redis.hasKey(LOCK)).isFalse();
    }

    @Test
    void 임베딩은_켜져_있을_때만_세_출처_수집_뒤에_한다() {
        YouthCenterSyncService youthCenter = mock(YouthCenterSyncService.class);
        Gov24SyncService gov24 = mock(Gov24SyncService.class);
        BokjiroSyncService bokjiro = mock(BokjiroSyncService.class);
        PolicyEmbeddingSyncService embedding = mock(PolicyEmbeddingSyncService.class);
        ConditionQuestionTextSyncService questionText = mock(ConditionQuestionTextSyncService.class);

        new PolicySyncJob(youthCenter, gov24, bokjiro, embedding, questionText, youthCenterProperties, gov24Properties,
                bokjiroProperties, aiSearch(false), redis).runExclusively(true, true, true);
        verify(embedding, never()).sync();

        new PolicySyncJob(youthCenter, gov24, bokjiro, embedding, questionText, youthCenterProperties, gov24Properties,
                bokjiroProperties, aiSearch(true), redis).runExclusively(true, true, true);
        InOrder order = inOrder(bokjiro, embedding);
        order.verify(bokjiro, times(2)).sync();
        order.verify(embedding).sync();
        // 원문 질문 다듬기는 수집 뒤, 임베딩 앞에서 켜짐 여부와 상관없이 부른다(꺼짐 판단은 서비스 안에서)
        InOrder questionOrder = inOrder(questionText, embedding);
        questionOrder.verify(questionText, times(2)).sync();
        questionOrder.verify(embedding).sync();
    }

    private static AiSearchProperties aiSearch(boolean enabled) {
        return new AiSearchProperties(enabled, "test-embedding", 100, 100, 30, 3000, Duration.ofSeconds(5), 0.65, 0.75);
    }
}
