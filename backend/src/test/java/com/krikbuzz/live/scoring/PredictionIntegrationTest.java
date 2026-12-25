package com.krikbuzz.live.scoring;

import com.krikbuzz.live.predictions.Predictions;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "krikbuzz.simulator.enabled=false")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PredictionIntegrationTest {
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


    @Autowired Predictions predictions;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    private static final UUID FAN = UUID.randomUUID();

    @Test @Order(1)
    void concurrentSubmissionsBeforeFirstBall() throws Exception {
        db.update("INSERT INTO accounts VALUES (?, 'pick@example.org', 'Fan', repeat('x',60), 'FAN')", FAN);
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> pick = () -> {
                gate.await(10, TimeUnit.SECONDS);
                try {
                    predictions.submit("demo", FAN, 1, 1, "0-5");
                    return true;
                } catch (Predictions.AlreadyPredicted duplicate) {
                    return false;
                }
            };
            var first = pool.submit(pick);
            var second = pool.submit(pick);
            assertNotEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
        predictions.submit("demo", FAN, 1, 2, "6-10");
        predictions.submit("demo", FAN, 1, 3, "0-5");
        predictions.submit("demo", FAN, 2, 1, "11+");
        predictions.submit("demo", FAN, 2, 3, "0-5");
        assertTrue(predictions.leaderboard("demo", 1).isEmpty());
    }

    @Test @Order(2)
    @DirtiesContext
    void earlyFinishAndPartialOver() {
        ledger.append("demo", 0, UUID.randomUUID(), new Outcome(0, WIDE, 0, null));
        assertThrows(Predictions.OverLocked.class, () -> predictions.submit("demo", FAN, 1, 1, "0-5"));
        for (int i = 1; i <= 10; i++) {
            ledger.append("demo", i, UUID.randomUUID(), OUT);
            if (i == 6) assertEquals(10, db.queryForObject(
                    "SELECT points FROM predictions WHERE innings_no=1 AND over_no=1", Integer.class));
        }
        assertThrows(Predictions.OverLocked.class, () -> predictions.submit("demo", FAN, 1, 4, "0-5"));
        ledger.append("demo", 11, UUID.randomUUID(), new Outcome(2, NONE, 0, null));
        assertAwards();
        ledger.append("demo", 12, UUID.randomUUID(), DOT);
        // Simulate a legacy missing award and an incorrect award for an unplayed over.
        db.update("UPDATE predictions SET actual_runs=NULL, points=NULL WHERE innings_no=1 AND over_no=1");
        db.update("UPDATE predictions SET actual_runs=0, points=10 WHERE over_no=3");
        predictions.leaderboard("demo", 1);
        assertEquals(2, db.queryForObject("SELECT count(*) FROM predictions WHERE over_no=3 AND points=10", Integer.class));
    }

    private void assertAwards() {
        assertEquals(List.of(10, 3, 0), db.queryForList("""
                SELECT points FROM predictions WHERE cycle=1 AND points IS NOT NULL
                ORDER BY innings_no, over_no
                """, Integer.class));
        assertEquals(2, db.queryForObject("""
                SELECT count(*) FROM predictions WHERE over_no=3 AND actual_runs IS NULL AND points IS NULL
                """, Integer.class));
        var row = predictions.leaderboard("demo", 1).getFirst();
        assertEquals(13, row.points());
        assertEquals(3, row.predictions());
    }

    @Test @Order(3)
    void restartRestoresLegacyAwardsWithoutLeakingAcrossCycles() throws Exception {
        assertAwards();
        assertEquals(2, ledger.latestCycle("demo"));
        mvc.perform(get("/api/matches/demo/leaderboard")).andExpect(status().isOk())
                .andExpect(jsonPath("$.cycle").value(2)).andExpect(jsonPath("$.leaderboard").isEmpty());
    }
}
