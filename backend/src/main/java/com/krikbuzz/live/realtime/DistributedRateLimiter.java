package com.krikbuzz.live.realtime;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Shared Redis rate-limit counter when Redis is enabled; returns null when disabled
 * or temporarily unreachable so callers fall back to local bounded windows.
 */
@Component
public class DistributedRateLimiter {
    private final StringRedisTemplate redis;
    private final boolean enabled;

    public DistributedRateLimiter(
            @Nullable StringRedisTemplate redis,
            @Value("${krikbuzz.redis.enabled:false}") boolean enabled) {
        this.redis = redis;
        this.enabled = enabled && redis != null;
    }

    public Boolean tryAcquire(String scope, String subject, int limit, long windowSeconds) {
        if (!enabled) return null;
        try {
            long bucket = System.currentTimeMillis() / (windowSeconds * 1000L);
            String key = "krikbuzz:rl:" + scope + ":" + subject + ":" + bucket;
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, Duration.ofSeconds(windowSeconds + 1));
            }
            return count == null || count <= limit;
        } catch (Exception ignored) {
            return null;
        }
    }
}
