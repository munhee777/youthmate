package com.youthmate.global.ratelimit;

import com.youthmate.global.exception.ErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RateLimiter {

    private static final String PREFIX = "rate:";

    // INCR과 만료 설정을 한 번에 처리해 만료 없는 키가 남지 않게 함
    private static final RedisScript<Long> INCREMENT = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 or redis.call('PTTL', KEYS[1]) < 0 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;

    public void consume(String key, int limit, Duration window) {
        if (increment(key, window) > limit) {
            throw new RateLimitExceededException(retryAfterSeconds(key));
        }
    }

    public long increment(String key, Duration window) {
        Long count = redis.execute(INCREMENT, List.of(PREFIX + key), String.valueOf(window.toMillis()));
        return count == null ? 0 : count;
    }

    // 오래 걸리는 작업 전에 자리를 먼저 잡아 동시 요청이 한도를 넘지 못하게 한다. 작업이 실패하면 release로 돌려준다
    public void reserve(String key, int limit, Duration window, ErrorCode errorCode) {
        if (increment(key, window) > limit) {
            release(key);
            throw new RateLimitExceededException(errorCode, retryAfterSeconds(key));
        }
    }

    public void release(String key) {
        redis.opsForValue().decrement(PREFIX + key);
    }

    // 이미 잡혀 있으면 false. 프로세스가 죽어도 ttl 뒤에는 풀린다
    public boolean tryAcquire(String key, Duration ttl) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(PREFIX + key, "1", ttl));
    }

    public void ensureBelow(String key, int limit) {
        ensureBelow(key, limit, ErrorCode.TOO_MANY_REQUESTS);
    }

    public void ensureBelow(String key, int limit, ErrorCode errorCode) {
        if (count(key) >= limit) {
            throw new RateLimitExceededException(errorCode, retryAfterSeconds(key));
        }
    }

    public long count(String key) {
        String value = redis.opsForValue().get(PREFIX + key);
        return value == null ? 0 : Long.parseLong(value);
    }

    public void reset(String key) {
        redis.delete(PREFIX + key);
    }

    private long retryAfterSeconds(String key) {
        Long millis = redis.getExpire(PREFIX + key, TimeUnit.MILLISECONDS);
        return millis == null || millis <= 0 ? 1 : Math.ceilDiv(millis, 1000);
    }
}
