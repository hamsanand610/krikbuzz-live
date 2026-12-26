package com.krikbuzz.live.realtime;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Atomic Redis Lua rate-limit counter when Redis is enabled; returns null when disabled
 * or temporarily unreachable so callers fall back to local bounded windows.
 */
@Component
public class DistributedRateLimiter {
    private static final DefaultRedisScript<Long> INCR_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end "
                    + "return c",
            Long.class);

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
            Long count = redis.execute(INCR_EXPIRE_SCRIPT, List.of(key), String.valueOf(windowSeconds + 1));
            return count == null || count <= limit;
        } catch (Exception ignored) {
            return null;
        }
    }
}
