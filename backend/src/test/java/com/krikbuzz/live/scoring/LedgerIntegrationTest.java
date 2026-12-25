package com.krikbuzz.live.scoring;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static com.krikbuzz.live.scoring.Outcome.Extra.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "krikbuzz.simulator.enabled=false")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LedgerIntegrationTest {
    private static final String SCHEMA = "score_" + UUID.randomUUID().toString().replace("-", "");
    private static final Outcome DOT = new Outcome(0, NONE, 0, null);
    private static final Outcome OUT = new Outcome(0, NONE, 0, Outcome.Dismissal.CAUGHT);

    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry config) {
        config.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:55439/krikbuzz_live?currentSchema=" + SCHEMA);
        config.add("JWT_SECRET", () -> java.util.Base64.getEncoder().encodeToString(
                io.jsonwebtoken.Jwts.SIG.HS256.key().build().getEncoded()));
        config.add("spring.flyway.schemas", () -> SCHEMA);
        config.add("spring.datasource.username", () -> "krikbuzz_app");
        config.add("spring.datasource.password", () -> System.getenv("KRIKBUZZ_TEST_PASSWORD"));
    }

    @Autowired MatchLedger ledger;
    @Autowired MockMvc mvc;

    @Test @Order(1)
    void publicContract() throws Exception {
        mvc.perform(get("/api/matches")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("demo"))
                .andExpect(jsonPath("$[0].teams[1].players.length()").value(11))
                .andExpect(jsonPath("$[0].innings[0].remainingBalls").value(120));
        mvc.perform(get("/api/matches/demo/balls?since=0")).andExpect(content().string("{\"balls\":[]}"));
        for (String query : List.of("", "?since=-1", "?since=abc")) {
            mvc.perform(get("/api/matches/demo/balls" + query)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/matches/unknown/balls?since=0")).andExpect(status().isNotFound());
        mvc.perform(post("/api/matches/demo/simulate")).andExpect(status().isForbidden());
    }

    @Test @Order(2)
    void concurrentAndIdempotent() throws Exception {
        var event = UUID.randomUUID();
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Long> task = () -> {
                gate.await(10, TimeUnit.SECONDS);
                return ledger.append("demo", 0, event, DOT);
            };
            var a = pool.submit(task);
            var b = pool.submit(task);
            assertEquals(1L, a.get(15, TimeUnit.SECONDS));
            assertEquals(1L, b.get(15, TimeUnit.SECONDS));
        }
        assertThrows(IllegalArgumentException.class, () -> ledger.append("demo", 0, event, OUT));
        assertThrows(IllegalStateException.class, () -> ledger.append("demo", 0, UUID.randomUUID(), DOT));
        assertEquals(1, ledger.after("demo", 0).size());
    }

    @Test @Order(3)
    @DirtiesContext
    void statsAndRollover() {
        for (int i = 1; i <= 20; i++) ledger.append("demo", i, UUID.randomUUID(), OUT);
        assertEquals("TIE", ledger.matches().getFirst().result().state());
        long seq = 21;
        for (var outcome : List.of(new Outcome(0, WIDE, 0, null), new Outcome(4, NO_BALL, 0, null),
                new Outcome(0, BYE, 2, null))) {
            ledger.append("demo", seq++, UUID.randomUUID(), outcome);
        }
        var match = ledger.matches().getFirst();
        assertEquals(2, match.cycle());
        assertEquals(6, match.bowling().getFirst().conceded());
        assertEquals("36.00", match.bowling().getFirst().economy().toString());
        assertEquals("200.00", match.batting().getFirst().strikeRate().toString());
    }

    @Test @Order(4)
    void freshContextRecoversStateAndReplay() throws Exception {
        var match = ledger.matches().getFirst();
        assertEquals(24L, match.lastSeq());
        assertEquals(8, match.innings().getFirst().runs());
        assertEquals(1, match.innings().getFirst().legalBalls());
        mvc.perform(get("/api/matches/demo/balls?since=20")).andExpect(status().isOk())
                .andExpect(jsonPath("$.balls.length()").value(4))
                .andExpect(jsonPath("$.balls[0].seq").value(21))
                .andExpect(jsonPath("$.balls[1].seq").value(22))
                .andExpect(jsonPath("$.balls[2].seq").value(23))
                .andExpect(jsonPath("$.balls[3].seq").value(24))
                .andExpect(jsonPath("$.balls[0].cycle").value(1))
                .andExpect(jsonPath("$.balls[1].cycle").value(2));
        assertEquals(25, ledger.append("demo", 24, UUID.randomUUID(), DOT));
    }

    @Test @Order(5)
    void competingWritersAndInvalidFreeHit() throws Exception {
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Long> task = () -> {
                gate.await(10, TimeUnit.SECONDS);
                try {
                    return ledger.append("demo", 25, UUID.randomUUID(), new Outcome(0, NO_BALL, 0, null));
                } catch (IllegalStateException stale) {
                    assertEquals("Stale cursor", stale.getMessage());
                    return 0L;
                }
            };
            var a = pool.submit(task);
            var b = pool.submit(task);
            assertEquals(26L, a.get(15, TimeUnit.SECONDS) + b.get(15, TimeUnit.SECONDS));
        }
        assertThrows(IllegalArgumentException.class, () -> ledger.append("demo", 26, UUID.randomUUID(), OUT));
        assertEquals(26L, ledger.matches().getFirst().lastSeq());
        assertEquals(1, ledger.after("demo", 25).size());
    }

    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    @Test @Order(6)
    void oneClockClaimAndCommittedNotification() throws Exception {
        var gate = new CyclicBarrier(2);
        var seen = new java.util.concurrent.ConcurrentLinkedQueue<CommittedDelivery>();
        var simulator = new DemoSimulator(ledger, event -> {
            var delivery = (CommittedDelivery) event;
            assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive());
            assertEquals(delivery.ball(), ledger.after("demo", 26).getFirst());
            seen.add(delivery);
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Void> tick = () -> {
                gate.await(10, TimeUnit.SECONDS);
                simulator.tick();
                return null;
            };
            var a = pool.submit(tick);
            var b = pool.submit(tick);
            a.get(15, TimeUnit.SECONDS);
            b.get(15, TimeUnit.SECONDS);
        }
        assertEquals(1, seen.size());
        assertEquals(27, seen.element().ball().seq());
        assertNull(ledger.simulateDue(new java.util.Random(1)));
    }

    @Test @Order(7)
    void accelerateOnlyTheClockUntilAnotherCycleStarts() {
        var random = new java.util.Random(42);
        for (int i = 1; i <= 350; i++) {
            db.update("UPDATE matches SET next_delivery_at=now() WHERE id='demo'");
            var ball = ledger.simulateDue(random).ball();
            assertEquals(27 + i, ball.seq());
            if (ball.cycle() == 3) {
                assertEquals(1, ball.innings());
                var history = ledger.after("demo", 0);
                assertEquals(ball.seq(), history.size());
                assertTrue(history.stream().anyMatch(b -> b.cycle() == 2 && b.innings() == 2));
                assertEquals(ball.runs(), ledger.matches().getFirst().innings().getFirst().runs());
                return;
            }
        }
        fail("Demo did not roll over");
    }
}
