package com.krikbuzz.live.realtime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;

import com.krikbuzz.live.ai.InningsSummaryService;
import com.krikbuzz.live.scoring.CommittedCommentary;
import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.MatchLedger;
import com.krikbuzz.live.scoring.MatchSocket;
import com.krikbuzz.live.scoring.Outcome;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

class RedisMultiInstanceTest {
    @Test
    void publishesAndDispatchesRemoteEventsWhileIgnoringSelfOrigin() throws Exception {
        var redis = Mockito.mock(StringRedisTemplate.class);
        var socket = Mockito.mock(MatchSocket.class);
        var mapper = new ObjectMapper();
        var busA = new RedisEventBus(redis, mapper, socket);
        var busB = new RedisEventBus(redis, mapper, socket);

        var ball = new MatchLedger.Ball(55L, 1, 1, "p1", "p2", "b1",
                new Outcome(4, Outcome.Extra.NONE, 0, null), 4, true);
        busA.onDelivery(new CommittedDelivery("demo", ball));

        var captor = ArgumentCaptor.forClass(String.class);
        Mockito.verify(redis).convertAndSend(eq(RedisEventBus.CHANNEL), captor.capture());
        byte[] bytes = captor.getValue().getBytes(StandardCharsets.UTF_8);

        // Same instance ignores its own event
        busA.onMessage(new DefaultMessage(RedisEventBus.CHANNEL.getBytes(StandardCharsets.UTF_8), bytes), null);
        Mockito.verify(socket, Mockito.never()).onRemoteDelivery(anyString());

        // Second replica dispatches remote delivery
        busB.onMessage(new DefaultMessage(RedisEventBus.CHANNEL.getBytes(StandardCharsets.UTF_8), bytes), null);
        Mockito.verify(socket).onRemoteDelivery("demo");

        // Commentary event from busA reaches busB
        busA.onCommentary(new CommittedCommentary("commentary", "demo", 55L, "FOUR! Great shot.", "llamacpp"));
        Mockito.verify(redis, Mockito.times(2)).convertAndSend(eq(RedisEventBus.CHANNEL), captor.capture());
        busB.onMessage(new DefaultMessage(RedisEventBus.CHANNEL.getBytes(StandardCharsets.UTF_8),
                captor.getValue().getBytes(StandardCharsets.UTF_8)), null);
        Mockito.verify(socket).onRemoteCommentary(Mockito.argThat(c -> c.seq() == 55L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void distributedRateLimiterEnforcesSharedCountsAndFallsBackOnError() {
        var redis = Mockito.mock(StringRedisTemplate.class);
        var ops = Mockito.mock(ValueOperations.class);
        Mockito.when(redis.opsForValue()).thenReturn(ops);
        Mockito.when(ops.increment(anyString())).thenReturn(1L, 5L, 6L);

        var limiter = new DistributedRateLimiter(redis, true);
        assertEquals(Boolean.TRUE, limiter.tryAcquire("chat", "u1", 5, 10));
        assertEquals(Boolean.TRUE, limiter.tryAcquire("chat", "u1", 5, 10));
        assertEquals(Boolean.FALSE, limiter.tryAcquire("chat", "u1", 5, 10));

        Mockito.when(ops.increment(anyString())).thenThrow(new RuntimeException("redis down"));
        assertNull(limiter.tryAcquire("chat", "u1", 5, 10));
    }

    @Test
    void formatsSingularAndPluralCricketUnitsCorrectly() {
        var inn = new MatchLedger.InningsDetail(1, "Coral Reef Comets", 5, 1, 1, "0.1", 119,
                null, null, new BigDecimal("30.00"), null, "Aarav", "Veyan", "Rohan", true);
        var p1 = new MatchLedger.PlayerStat("p1", "Aarav", "BAT", "Coral Reef Comets", 1, 4, 1, 1, 0,
                new BigDecimal("400.00"), 0, 0, 0, BigDecimal.ZERO);
        var p2 = new MatchLedger.PlayerStat("p2", "Rohan", "BOWL", "Silver Ridge Kites", 1, 0, 0, 0, 0,
                BigDecimal.ZERO, 1, 1, 1, new BigDecimal("6.00"));
        var b1 = new MatchLedger.BallSummary(1L, 1, "0.1", "Rohan", "Aarav", 4, 4, "NONE", null);
        var ctx = new MatchLedger.AskContext("demo", 1, 20, null, List.of(inn), List.of(p1, p2), List.of(b1));

        var highlights = InningsSummaryService.computeThreeHighlights(ctx, inn);
        String combined = highlights.stream().map(InningsSummaryService.Highlight::detail).reduce("", (a, b) -> a + " " + b);
        assertTrue(combined.contains("1 ball (1 four, 0 sixes)"));
        assertTrue(combined.contains("1 wicket for 1 run."));
        assertFalse(combined.contains("1 fours"));
        assertFalse(combined.contains("1 balls"));
    }
}
