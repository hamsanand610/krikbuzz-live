package com.krikbuzz.live.realtime;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.live.ai.CommentaryRepository;
import com.krikbuzz.live.scoring.CommittedChat;
import com.krikbuzz.live.scoring.CommittedCommentary;
import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.CommittedSummary;
import com.krikbuzz.live.scoring.MatchLedger;
import com.krikbuzz.live.scoring.MatchSocket;
import com.krikbuzz.live.scoring.Outcome;
import io.jsonwebtoken.Jwts;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;

/**
 * Genuine Redis 7 + PostgreSQL 17 multi-instance integration test (no mocked Redis).
 */
@SpringBootTest(properties = "krikbuzz.simulator.enabled=false")
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_REDIS", matches = "true")
class RedisMultiInstanceIntegrationTest {
    private static final SecretKey KEY = Jwts.SIG.HS256.key().build();
    private static final String SCHEMA = "redis_g1_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry config) {
        config.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:55439/krikbuzz_live?currentSchema=" + SCHEMA);
        config.add("JWT_SECRET", () -> Base64.getEncoder().encodeToString(KEY.getEncoded()));
        config.add("spring.flyway.schemas", () -> SCHEMA);
        config.add("spring.datasource.username", () -> "krikbuzz_app");
        config.add("spring.datasource.password", () -> System.getenv("KRIKBUZZ_TEST_PASSWORD"));
        config.add("krikbuzz.ai.enabled", () -> "false");
    }

    @Autowired MatchLedger ledger;
    @Autowired CommentaryRepository commentaryRepo;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired ObjectMapper json;

    @Test
    void verifiesRealRedisPubSubDistributedRateLimitAndSkipLockedClaims() throws Exception {
        String host = Optional.ofNullable(System.getenv("KRIKBUZZ_TEST_REDIS_HOST")).orElse("127.0.0.1");
        int port = Integer.parseInt(Optional.ofNullable(System.getenv("KRIKBUZZ_TEST_REDIS_PORT")).orElse("6379"));
        var cfg = new RedisStandaloneConfiguration(host, port);
        String pass = System.getenv("KRIKBUZZ_TEST_REDIS_PASSWORD");
        if (pass != null && !pass.isBlank()) cfg.setPassword(pass);

        var factory = new LettuceConnectionFactory(cfg);
        factory.afterPropertiesSet();
        var redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();

        var socketA = Mockito.mock(MatchSocket.class);
        var socketB = Mockito.mock(MatchSocket.class);
        var deliveryLatch = new CountDownLatch(1);
        var chatLatch = new CountDownLatch(1);
        var commentaryLatch = new CountDownLatch(1);
        var summaryLatch = new CountDownLatch(1);

        Mockito.doAnswer(inv -> { deliveryLatch.countDown(); return null; }).when(socketB).onRemoteDelivery("demo");
        Mockito.doAnswer(inv -> { chatLatch.countDown(); return null; }).when(socketB).onRemoteChat(Mockito.eq("demo"), Mockito.any());
        Mockito.doAnswer(inv -> { commentaryLatch.countDown(); return null; }).when(socketB).onRemoteCommentary(Mockito.any());
        Mockito.doAnswer(inv -> { summaryLatch.countDown(); return null; }).when(socketB).onRemoteSummary(Mockito.any());

        var busA = new RedisEventBus(redis, json, socketA);
        var busB = new RedisEventBus(redis, json, socketB);

        var containerA = new RedisMessageListenerContainer();
        containerA.setConnectionFactory(factory);
        containerA.addMessageListener(busA, new ChannelTopic(RedisEventBus.CHANNEL));
        containerA.afterPropertiesSet();
        containerA.start();

        var containerB = new RedisMessageListenerContainer();
        containerB.setConnectionFactory(factory);
        containerB.addMessageListener(busB, new ChannelTopic(RedisEventBus.CHANNEL));
        containerB.afterPropertiesSet();
        containerB.start();

        try {
            // Wait briefly for Redis subscriptions to become active
            Thread.sleep(250);

            // 1. Commit a real ball in PG17 and propagate from replica A -> replica B
            long beforeSeq = ledger.latestCycle("demo") > 0 ? ledger.after("demo", 0).size() : 0;
            long seq = ledger.append("demo", beforeSeq, UUID.randomUUID(), new Outcome(4, Outcome.Extra.NONE, 0, null));
            var ball = new MatchLedger.Ball(seq, 1, 1, "reef-1", "reef-2", "ridge-7",
                    new Outcome(4, Outcome.Extra.NONE, 0, null), 4, true);

            busA.onDelivery(new CommittedDelivery("demo", ball));
            busA.onChat(new CommittedChat("demo", Map.of("type", "chat", "text", "Hello from A")));
            busA.onCommentary(new CommittedCommentary("commentary", "demo", seq, "FOUR! Boundary.", "llamacpp"));
            busA.onSummary(new CommittedSummary("summary", "demo", 1, 1, "Coral Reef Comets", "4/0", "0.1",
                    "AI_READY", "llamacpp", "Strong start.", List.of()));

            assertTrue(deliveryLatch.await(5, TimeUnit.SECONDS), "Replica B received delivery");
            assertTrue(chatLatch.await(5, TimeUnit.SECONDS), "Replica B received chat");
            assertTrue(commentaryLatch.await(5, TimeUnit.SECONDS), "Replica B received commentary");
            assertTrue(summaryLatch.await(5, TimeUnit.SECONDS), "Replica B received summary");
            Mockito.verify(socketA, Mockito.never()).onRemoteDelivery("demo");

            // 2. Ordered PostgreSQL replay returns seq
            var replayed = ledger.after("demo", Math.max(0, seq - 1));
            assertEquals(1, replayed.size());
            assertEquals(seq, replayed.getFirst().seq());

            // 3. Cross-replica atomic Lua rate limiter (3 on A + 2 on B = 5 allowed, 6th blocked)
            var limiterA = new DistributedRateLimiter(redis, true);
            var limiterB = new DistributedRateLimiter(redis, true);
            String subject = "user-" + UUID.randomUUID();
            assertEquals(Boolean.TRUE, limiterA.tryAcquire("chat", subject, 5, 30));
            assertEquals(Boolean.TRUE, limiterB.tryAcquire("chat", subject, 5, 30));
            assertEquals(Boolean.TRUE, limiterA.tryAcquire("chat", subject, 5, 30));
            assertEquals(Boolean.TRUE, limiterB.tryAcquire("chat", subject, 5, 30));
            assertEquals(Boolean.TRUE, limiterA.tryAcquire("chat", subject, 5, 30));
            assertEquals(Boolean.FALSE, limiterB.tryAcquire("chat", subject, 5, 30));

            // 4. CommentaryRepository FOR UPDATE SKIP LOCKED claims job once across replicas (respecting 6s live grace)
            commentaryRepo.enqueue("demo", seq);
            db.update("UPDATE delivery_commentary SET updated_at = now() - interval '10 seconds' WHERE match_id = 'demo' AND seq = ?", seq);
            var claimA = commentaryRepo.pending(5);
            var claimB = commentaryRepo.pending(5);
            assertTrue(claimA.stream().anyMatch(j -> j.seq() == seq));
            assertTrue(claimB.stream().noneMatch(j -> j.seq() == seq));

            // 5. Redis outage returns null safely (local fallback)
            var badFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 6399));
            badFactory.afterPropertiesSet();
            var badRedis = new StringRedisTemplate(badFactory);
            badRedis.afterPropertiesSet();
            var fallbackLimiter = new DistributedRateLimiter(badRedis, true);
            assertNull(fallbackLimiter.tryAcquire("ask", "127.0.0.1", 10, 10));
            badFactory.destroy();
        } finally {
            containerA.stop();
            containerB.stop();
            factory.destroy();
        }
    }
}
