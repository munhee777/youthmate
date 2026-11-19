package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

@SpringBootTest
class YouthCenterSyncJobTest {

    @Autowired StringRedisTemplate redis;
    @Autowired YouthCenterProperties properties;

    @AfterEach
    void tearDown() {
        redis.delete("lock:youth-center-sync");
    }

    @Test
    void 다른_인스턴스가_잠금을_잡고_있으면_건너뛰고_끝나면_자기_잠금만_푼다() {
        YouthCenterSyncService service = mock(YouthCenterSyncService.class);
        YouthCenterSyncJob job = new YouthCenterSyncJob(service, properties, redis);

        redis.opsForValue().set("lock:youth-center-sync", "other-instance", Duration.ofMinutes(1));
        job.runExclusively();
        verify(service, never()).sync();
        assertThat(redis.opsForValue().get("lock:youth-center-sync")).isEqualTo("other-instance");

        redis.delete("lock:youth-center-sync");
        when(service.sync()).thenThrow(new YouthCenterException("호출 실패"));
        job.runExclusively();
        verify(service).sync();
        assertThat(redis.hasKey("lock:youth-center-sync")).isFalse();
    }
}
