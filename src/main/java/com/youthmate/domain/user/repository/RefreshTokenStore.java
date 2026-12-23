package com.youthmate.domain.user.repository;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RefreshTokenStore {

    // refresh:{hash} → userId, refresh-used:{hash} → 재사용 감지용, refresh-grace:{hash} → 유예 시간 동안의 재사용 허용,
    // refresh-prev:{hash} → 바로 앞 토큰의 해시(로그인을 끝낼 때 유예 중인 토큰까지 지우는 용도), refresh-user:{userId} → 전체 폐기용
    private static final String ACTIVE = "refresh:";
    private static final String USED = "refresh-used:";
    private static final String GRACE = "refresh-grace:";
    private static final String PREVIOUS = "refresh-prev:";
    private static final String USER = "refresh-user:";

    // 조회·삭제·사용 표시를 원자적으로 처리 (동시 갱신 시 한쪽만 성공)
    private static final RedisScript<String> CONSUME = RedisScript.of("""
            local userId = redis.call('GET', KEYS[1])
            if userId then
              local ttl = redis.call('PTTL', KEYS[1])
              redis.call('DEL', KEYS[1])
              if ttl > 0 then redis.call('SET', KEYS[2], userId, 'PX', ttl) end
              redis.call('SET', KEYS[3], userId, 'PX', ARGV[1])
              return userId
            end
            local graceOf = redis.call('GET', KEYS[3])
            if graceOf then return 'GRACE:' .. graceOf end
            local usedBy = redis.call('GET', KEYS[2])
            if usedBy then return 'REUSED:' .. usedBy end
            return false
            """, String.class);

    private final StringRedisTemplate redis;

    public void save(String tokenHash, long userId, Duration ttl) {
        redis.opsForValue().set(ACTIVE + tokenHash, String.valueOf(userId), ttl);
        redis.opsForSet().add(USER + userId, tokenHash);
        redis.expire(USER + userId, ttl);
    }

    public void linkPrevious(String tokenHash, String previousHash, Duration reuseGrace) {
        redis.opsForValue().set(PREVIOUS + tokenHash, previousHash, reuseGrace);
    }

    public ConsumeResult consume(String tokenHash, Duration reuseGrace) {
        String result = redis.execute(CONSUME, List.of(ACTIVE + tokenHash, USED + tokenHash, GRACE + tokenHash),
                String.valueOf(reuseGrace.toMillis()));
        if (result == null) {
            return ConsumeResult.invalid();
        }
        if (result.startsWith("GRACE:")) {
            return ConsumeResult.valid(Long.parseLong(result.substring("GRACE:".length())));
        }
        if (result.startsWith("REUSED:")) {
            return ConsumeResult.reused(Long.parseLong(result.substring("REUSED:".length())));
        }
        long userId = Long.parseLong(result);
        redis.opsForSet().remove(USER + userId, tokenHash);
        return ConsumeResult.valid(userId);
    }

    public void delete(String tokenHash) {
        Optional.ofNullable(redis.opsForValue().getAndDelete(ACTIVE + tokenHash))
                .ifPresent(userId -> redis.opsForSet().remove(USER + userId, tokenHash));
        // 끝낸 로그인의 토큰이 다시 와도 탈취로 보고 다른 기기까지 로그아웃시키지 않도록 사용 표시도 함께 지운다
        for (String hash = tokenHash; hash != null; hash = redis.opsForValue().getAndDelete(PREVIOUS + hash)) {
            redis.delete(List.of(GRACE + hash, USED + hash));
        }
    }

    public void deleteAllOf(long userId) {
        Set<String> hashes = redis.opsForSet().members(USER + userId);
        if (hashes != null) {
            hashes.forEach(this::delete);
        }
        redis.delete(USER + userId);
    }

    public record ConsumeResult(Status status, Long userId) {

        public enum Status { VALID, REUSED, INVALID }

        static ConsumeResult valid(long userId) {
            return new ConsumeResult(Status.VALID, userId);
        }

        static ConsumeResult reused(long userId) {
            return new ConsumeResult(Status.REUSED, userId);
        }

        static ConsumeResult invalid() {
            return new ConsumeResult(Status.INVALID, null);
        }
    }
}
