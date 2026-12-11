package com.youthmate.domain.policy.collect;

import com.youthmate.domain.eligibility.service.ConditionQuestionTextSyncService;
import com.youthmate.domain.policy.search.AiSearchProperties;
import com.youthmate.domain.policy.search.PolicyEmbeddingSyncService;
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

// 정부24는 온통청년 정책과, 복지로는 둘 다와의 중복 연결을 보므로 온통청년 → 정부24 → 복지로 순서로 수집한다
@Slf4j
@Component
@RequiredArgsConstructor
public class PolicySyncJob {

    private static final String LOCK_KEY = "lock:policy-sync";
    private static final Duration LOCK_TTL = Duration.ofMinutes(60);
    // 내가 건 잠금일 때만 푼다(만료 후 다른 인스턴스가 건 잠금을 지우지 않도록)
    private static final RedisScript<Long> UNLOCK = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);

    private final YouthCenterSyncService youthCenterSync;
    private final Gov24SyncService gov24Sync;
    private final BokjiroSyncService bokjiroSync;
    private final PolicyEmbeddingSyncService embeddingSync;
    private final ConditionQuestionTextSyncService questionTextSync;
    private final YouthCenterProperties youthCenterProperties;
    private final Gov24Properties gov24Properties;
    private final BokjiroProperties bokjiroProperties;
    private final AiSearchProperties aiSearchProperties;
    private final StringRedisTemplate redis;

    @Scheduled(cron = "${youthmate.youth-center.sync.cron}", zone = "Asia/Seoul")
    public void scheduled() {
        runExclusively(youthCenterProperties.sync().enabled(), gov24Properties.sync().enabled(),
                bokjiroProperties.sync().enabled());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        runExclusively(youthCenterProperties.sync().runOnStartup(), gov24Properties.sync().runOnStartup(),
                bokjiroProperties.sync().runOnStartup());
    }

    // 여러 인스턴스가 같은 시각에 깨어나도 한 곳에서만 수집한다
    void runExclusively(boolean youthCenter, boolean gov24, boolean bokjiro) {
        if (!youthCenter && !gov24 && !bokjiro) {
            return;
        }
        String token = UUID.randomUUID().toString();
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(LOCK_KEY, token, LOCK_TTL))) {
            log.info("정책 동기화가 이미 실행 중이라 건너뜀");
            return;
        }
        try {
            if (youthCenter) {
                run("온통청년", youthCenterSync::sync);
            }
            if (gov24) {
                run("정부24", gov24Sync::sync);
            }
            if (bokjiro) {
                run("복지로", bokjiroSync::sync);
            }
            // 서류 분리(수집 중)가 끝난 최신 버전의 원문 조건만 다듬는다. 꺼져 있으면 sync()가 바로 끝난다
            run("원문 질문 다듬기", questionTextSync::sync);
            // 바뀐 정책 글만 다시 임베딩하므로 세 출처를 모두 수집한 뒤에 한다
            if (aiSearchProperties.enabled()) {
                run("정책 임베딩", embeddingSync::sync);
            }
        } finally {
            redis.execute(UNLOCK, List.of(LOCK_KEY), token);
        }
    }

    // 한 출처가 실패해도 다음 출처는 수집한다
    private static void run(String name, Runnable sync) {
        try {
            sync.run();
        } catch (RuntimeException e) {
            log.error("{} 동기화 실패", name, e);
        }
    }
}
