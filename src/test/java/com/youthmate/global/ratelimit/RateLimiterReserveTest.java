package com.youthmate.global.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.global.exception.ErrorCode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class RateLimiterReserveTest {

    @Autowired RateLimiter rateLimiter;

    private final String key = "reserve-test:" + UUID.randomUUID();

    @AfterEach
    void tearDown() {
        rateLimiter.reset(key);
    }

    @Test
    void 동시에_자리를_잡아도_한도만큼만_통과한다() throws Exception {
        int limit = 5;
        int threads = 30;
        CountDownLatch ready = new CountDownLatch(1);
        AtomicInteger passed = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.await();
                try {
                    rateLimiter.reserve(key, limit, Duration.ofMinutes(1), ErrorCode.DRAFT_USER_LIMIT);
                    passed.incrementAndGet();
                } catch (RateLimitExceededException ignored) {
                    // 한도 초과
                }
                return null;
            }));
        }
        ready.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertThat(passed.get()).isEqualTo(limit);
        assertThat(rateLimiter.count(key)).isEqualTo(limit);
    }

    @Test
    void 돌려주면_자리가_다시_생기고_한도_초과_요청은_횟수를_남기지_않는다() {
        rateLimiter.reserve(key, 1, Duration.ofMinutes(1), ErrorCode.DRAFT_USER_LIMIT);
        assertThatThrownBy(() -> rateLimiter.reserve(key, 1, Duration.ofMinutes(1), ErrorCode.DRAFT_USER_LIMIT))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(rateLimiter.count(key)).isEqualTo(1);

        rateLimiter.release(key);
        rateLimiter.reserve(key, 1, Duration.ofMinutes(1), ErrorCode.DRAFT_USER_LIMIT);
        assertThat(rateLimiter.count(key)).isEqualTo(1);
    }

    @Test
    void 잠금은_한_번만_잡히고_풀면_다시_잡을_수_있다() {
        assertThat(rateLimiter.tryAcquire(key, Duration.ofSeconds(30))).isTrue();
        assertThat(rateLimiter.tryAcquire(key, Duration.ofSeconds(30))).isFalse();
        rateLimiter.reset(key);
        assertThat(rateLimiter.tryAcquire(key, Duration.ofSeconds(30))).isTrue();
    }
}
