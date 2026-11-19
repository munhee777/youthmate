package com.youthmate.domain.policy.collect;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class YouthCenterSyncJob {

    private static final String LOCK_KEY = "lock:youth-center-sync";
    private static final Duration LOCK_TTL = Duration.ofMinutes(30);
    // 내가 건 잠금일 때만 푼다(만료 후 다른 인스턴스가 건 잠금을 지우지 않도록)
    private static final RedisScript<Long> UNLOCK = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);

    private final YouthCenterSyncService syncService;
    private final YouthCenterProperties properties;
    private final StringRedisTemplate redis;

    @Scheduled(cron = "${youthmate.youth-center.sync.cron}", zone = "Asia/Seoul")
    public void scheduled() {
        if (properties.sync().enabled()) {
            runExclusively();
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (properties.sync().runOnStartup()) {
            runExclusively();
        }
    }

    // 여러 인스턴스가 같은 시각에 깨어나도 한 곳에서만 수집한다
    void runExclusively() {
        String token = UUID.randomUUID().toString();
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(LOCK_KEY, token, LOCK_TTL))) {
            log.info("온통청년 동기화가 이미 실행 중이라 건너뜀");
            return;
        }
        try {
            syncService.sync();
        } catch (RuntimeException e) {
            log.error("온통청년 동기화 실패", e);
        } finally {
            redis.execute(UNLOCK, List.of(LOCK_KEY), token);
        }
    }
}
