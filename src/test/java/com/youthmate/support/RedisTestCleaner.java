package com.youthmate.support;

import java.util.Set;
import org.springframework.data.redis.core.StringRedisTemplate;

public final class RedisTestCleaner {

    private RedisTestCleaner() {
    }

    public static void clearRateLimits(StringRedisTemplate redis) {
        Set<String> keys = redis.keys("rate:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }
}
