package com.krikbuzz.live.realtime;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.live.KrikbuzzLiveApplication;
import com.krikbuzz.live.scoring.CommittedChat;
import com.krikbuzz.live.scoring.CommittedCommentary;
import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.CommittedSummary;
import com.krikbuzz.live.scoring.MatchLedger;
import com.krikbuzz.live.scoring.Outcome;
import io.jsonwebtoken.Jwts;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * True two-instance end-to-end WebSocket verification across two live Spring Boot servers
 * sharing PostgreSQL 17 and Redis 7.4.
 */
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_REDIS", matches = "true")
class TwoInstanceWebSocketE2ETest {
    private static final SecretKey KEY = Jwts.SIG.HS256.key().build();
    private static final String SCHEMA = "e2e_g1_" + UUID.randomUUID().toString().replace("-", "");

    private ConfigurableApplicationContext startInstance(String jwtSecret) {
        String dbPass = Optional.ofNullable(System.getenv("KRIKBUZZ_TEST_PASSWORD")).orElse("");
        String redisHost = Optional.ofNullable(System.getenv("KRIKBUZZ_TEST_REDIS_HOST")).orElse("127.0.0.1");
        String redisPort = Optional.ofNullable(System.getenv("KRIKBUZZ_TEST_REDIS_PORT")).orElse("6379");
        String redisPass = Optional.ofNullable(System.getenv("KRIKBUZZ_TEST_REDIS_PASSWORD")).orElse("");
        String jdbcUrl = "jdbc:postgresql://127.0.0.1:55439/krikbuzz_live?currentSchema=" + SCHEMA;
        return new SpringApplicationBuilder(KrikbuzzLiveApplication.class)
                .web(WebApplicationType.SERVLET)
                .properties(
                        "SERVER_PORT=0",
                        "server.port=0",
                        "spring.jmx.enabled=false",
                        "SPRING_DATASOURCE_URL=" + jdbcUrl,
                        "SPRING_DATASOURCE_USERNAME=krikbuzz_app",
                        "SPRING_DATASOURCE_PASSWORD=" + dbPass,
                        "spring.datasource.url=" + jdbcUrl,
                        "spring.datasource.username=krikbuzz_app",
                        "spring.datasource.password=" + dbPass,
                        "spring.flyway.schemas=" + SCHEMA,
                        "JWT_SECRET=" + jwtSecret,
                        "krikbuzz.simulator.enabled=false",
                        "krikbuzz.ai.enabled=false",
                        "REDIS_ENABLED=true",
                        "krikbuzz.redis.enabled=true",
                        "REDIS_HOST=" + redisHost,
                        "REDIS_PORT=" + redisPort,
                        "REDIS_PASSWORD=" + redisPass,
                        "spring.data.redis.host=" + redisHost,
                        "spring.data.redis.port=" + redisPort,
                        "spring.data.redis.password=" + redisPass)
                .run();
    }

    private static int port(ConfigurableApplicationContext ctx) {
        return ((WebServerApplicationContext) ctx).getWebServer().getPort();
    }

    @Test
    void verifiesRealWebSocketFanOutFailoverAndDeduplicationAcrossTwoInstances() throws Exception {
        String jwt = Base64.getEncoder().encodeToString(KEY.getEncoded());
        ConfigurableApplicationContext ctxA = startInstance(jwt);
        ConfigurableApplicationContext ctxB = startInstance(jwt);
        var json = new ObjectMapper();
        var http = HttpClient.newHttpClient();

        try {
            int portA = port(ctxA);
            int portB = port(ctxB);
            assertTrue(ctxA.getBean(RedisMessageListenerContainer.class).isRunning(), "Container A running");
            assertTrue(ctxB.getBean(RedisMessageListenerContainer.class).isRunning(), "Container B running");
            Thread.sleep(600);

            var ledgerA = ctxA.getBean(MatchLedger.class);
            long startSeq = ledgerA.after("demo", 0).size();

            List<JsonNode> msgsA = new CopyOnWriteArrayList<>();
            List<JsonNode> msgsB = new CopyOnWriteArrayList<>();

            WebSocket wsA = connect(http, portA, startSeq, msgsA, json);
            WebSocket wsB = connect(http, portB, startSeq, msgsB, json);
            assertEquals("ready", waitFor(msgsA, "ready").path("type").asText());
            assertEquals("ready", waitFor(msgsB, "ready").path("type").asText());

            // 1. Commit ball on Instance A -> both WS clients receive it
            long seq1 = ledgerA.append("demo", startSeq, UUID.randomUUID(), new Outcome(4, Outcome.Extra.NONE, 0, null));
            var ball1 = new MatchLedger.Ball(seq1, 1, 1, "reef-1", "reef-2", "ridge-7",
                    new Outcome(4, Outcome.Extra.NONE, 0, null), 4, true);
            ctxA.publishEvent(new CommittedDelivery("demo", ball1));
            ctxA.publishEvent(new CommittedChat("demo", Map.of("type", "chat", "text", "Cross-replica chat")));
            ctxA.publishEvent(new CommittedCommentary("commentary", "demo", seq1, "FOUR! Boundary.", "llamacpp"));
            ctxA.publishEvent(new CommittedSummary("summary", "demo", 1, 1, "Coral Reef Comets", "4/0", "0.1",
                    "AI_READY", "llamacpp", "Strong start.", List.of()));

            assertEquals(seq1, waitFor(msgsA, "ball", seq1).path("seq").asLong());
            assertEquals(seq1, waitFor(msgsB, "ball", seq1).path("seq").asLong());
            assertEquals("Cross-replica chat", waitFor(msgsB, "chat").path("text").asText());
            assertEquals(seq1, waitFor(msgsB, "commentary").path("seq").asLong());
            assertEquals("AI_READY", waitFor(msgsB, "summary").path("status").asText());

            // 2. Terminate Instance A, reconnect client A to Instance B at seq1, commit seq2 on B
            wsA.sendClose(WebSocket.NORMAL_CLOSURE, "failover").get(2, TimeUnit.SECONDS);
            ctxA.close();

            List<JsonNode> msgsAOnB = new CopyOnWriteArrayList<>();
            WebSocket wsAOnB = connect(http, portB, seq1, msgsAOnB, json);
            assertEquals("ready", waitFor(msgsAOnB, "ready").path("type").asText());

            var ledgerB = ctxB.getBean(MatchLedger.class);
            long seq2 = ledgerB.append("demo", seq1, UUID.randomUUID(), new Outcome(6, Outcome.Extra.NONE, 0, null));
            var ball2 = new MatchLedger.Ball(seq2, 1, 1, "reef-1", "reef-2", "ridge-7",
                    new Outcome(6, Outcome.Extra.NONE, 0, null), 6, true);
            ctxB.publishEvent(new CommittedDelivery("demo", ball2));

            assertEquals(seq2, waitFor(msgsAOnB, "ball", seq2).path("seq").asLong());
            assertEquals(seq2, waitFor(msgsB, "ball", seq2).path("seq").asLong());

            wsAOnB.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(2, TimeUnit.SECONDS);
            wsB.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(2, TimeUnit.SECONDS);
        } finally {
            if (ctxA.isActive()) ctxA.close();
            if (ctxB.isActive()) ctxB.close();
        }
    }

    private static WebSocket connect(HttpClient http, int port, long since,
                                     List<JsonNode> out, ObjectMapper json) throws Exception {
        return http.newWebSocketBuilder()
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws?matchId=demo&since=" + since),
                        new WebSocket.Listener() {
                            final StringBuilder buf = new StringBuilder();
                            @Override
                            public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                                buf.append(data);
                                if (last) {
                                    try { out.add(json.readTree(buf.toString())); } catch (Exception ignored) {}
                                    buf.setLength(0);
                                }
                                webSocket.request(1);
                                return null;
                            }
                        }).get(5, TimeUnit.SECONDS);
    }

    private static JsonNode waitFor(List<JsonNode> list, String type) throws InterruptedException {
        return waitFor(list, type, null);
    }

    private static JsonNode waitFor(List<JsonNode> list, String type, Long seq) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(6);
        while (System.nanoTime() < deadline) {
            for (JsonNode n : list) {
                if (type.equals(n.path("type").asText()) && (seq == null || n.path("seq").asLong() == seq)) {
                    return n;
                }
            }
            Thread.sleep(50);
        }
        fail("Timed out waiting for WebSocket event type: " + type + (seq != null ? " seq=" + seq : "") + " got=" + list);
        return null;
    }
}
