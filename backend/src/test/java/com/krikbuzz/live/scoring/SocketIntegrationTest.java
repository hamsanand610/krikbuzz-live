package com.krikbuzz.live.scoring;

import java.net.URI;
import com.krikbuzz.live.chat.ChatModeration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"krikbuzz.simulator.enabled=false", "GEMINI_API_KEY="})
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SocketIntegrationTest {
    private static final String SCHEMA = "ws_" + UUID.randomUUID().toString().replace("-", "");
    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry config) {
        config.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:55439/krikbuzz_live?currentSchema=" + SCHEMA);
        config.add("JWT_SECRET", () -> java.util.Base64.getEncoder().encodeToString(
                io.jsonwebtoken.Jwts.SIG.HS256.key().build().getEncoded()));
        config.add("spring.flyway.schemas", () -> SCHEMA);
        config.add("spring.datasource.username", () -> "krikbuzz_app");
        config.add("spring.datasource.password", () -> System.getenv("KRIKBUZZ_TEST_PASSWORD"));
    }

    @MockitoSpyBean ChatModeration moderation;
    @LocalServerPort int port;
    @Autowired MatchSocket hub;
    @Autowired MatchLedger ledger;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<WebSocket> sockets = new CopyOnWriteArrayList<>();

    private URI url(String query) {
        return URI.create("ws://127.0.0.1:" + port + "/ws?" + query);
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) fail("Socket timeout");
            Thread.sleep(10);
        }
    }

    @AfterEach
    void cleanup() throws Exception {
        sockets.forEach(WebSocket::abort);
        await(() -> hub.active() == 0);
        client.shutdownNow();
    }

    private final class Fan implements WebSocket.Listener {
        final List<Long> sequences = new CopyOnWriteArrayList<>();
        final List<Long> delays = new CopyOnWriteArrayList<>();
        final StringBuilder parts = new StringBuilder();
        final List<String> chats = new CopyOnWriteArrayList<>();
        volatile boolean ready;
        volatile JsonNode last;
        volatile int closed;
        WebSocket socket;

        Fan(long since) {
            socket = client.newWebSocketBuilder().buildAsync(url("matchId=demo&since=" + since), this)
                    .orTimeout(10, TimeUnit.SECONDS).join();
            sockets.add(socket);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean end) {
            parts.append(data);
            if (end) {
                long received = System.currentTimeMillis();
                var row = json.readTree(parts.toString());
                parts.setLength(0);
                if ("ready".equals(row.get("type").asString())) ready = true;
                else if ("chat".equals(row.get("type").asString())) chats.add(row.get("text").asString());
                else {
                    assertEquals("ball", row.get("type").asString());
                    last = row;
                    delays.add(received - row.get("recordedAt").asLong());
                    sequences.add(row.get("seq").asLong());
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            closed = code;
            return null;
        }
    }

    @Test @Order(1)
    void rejectBadHandshakes() {
        for (var q : List.of("matchId=demo", "matchId=missing&since=0", "matchId=demo&since=-1",
                "matchId=demo&since=1", "matchId=demo&since=x", "matchId=demo&since=0&since=0",
                "matchId=demo&since=9999999999999999999")) {
            assertThrows(CompletionException.class, () -> client.newWebSocketBuilder()
                    .buildAsync(url(q), new WebSocket.Listener() {}).join());
        }
        assertThrows(CompletionException.class, () -> client.newWebSocketBuilder()
                .header("Origin", "https://invalid.example")
                .buildAsync(url("matchId=demo&since=0"), new WebSocket.Listener() {}).join());
    }

    private final Random outcomes = new Random(7);

    private void tick() {
        db.update("UPDATE matches SET next_delivery_at=now() WHERE id='demo'");
        hub.committed(Objects.requireNonNull(ledger.simulateDue(outcomes)));
    }

    @Test @Order(2)
    @DirtiesContext
    void fanout() throws Exception {
        // Withhold demand on a separate real connection for the entire measurement.
        sockets.add(client.newWebSocketBuilder().buildAsync(url("matchId=demo&since=0"),
                new WebSocket.Listener() {
                    @Override public void onOpen(WebSocket socket) {}
                }).join());
        var fans = new ArrayList<Fan>();
        for (int i = 0; i < 50; i++) fans.add(new Fan(0));
        await(() -> fans.stream().allMatch(f -> f.ready));
        assertEquals(51, hub.active());
        var expected = new ArrayList<Long>();
        for (long seq = 1; seq <= 10; seq++) {
            tick();
            expected.add(seq);
            await(() -> fans.stream().allMatch(f -> f.sequences.size() >= expected.size()));
            Thread.sleep(100);
        }
        fans.forEach(f -> assertEquals(expected, f.sequences));
        var times = fans.stream().flatMap(f -> f.delays.stream()).sorted().toList();
        assertEquals(500, times.size());
        System.out.printf("M3 deliveries=500 p95=%d p99=%d max=%d ms%n", times.get(474), times.get(494), times.getLast());
        assertTrue(times.getLast() < 1000);
        for (int i = 51; i < 64; i++) new Fan(10);
        await(() -> hub.active() == 64);
        var overflow = new Fan(10);
        await(() -> overflow.closed == 1013);
    }

    @Test @Order(3)
    void restartReplayAndConcurrentCommits() throws Exception {
        assertEquals(10, ledger.cursor("demo"));
        var first = new Fan(5);
        await(() -> first.ready);
        assertEquals(List.of(6L, 7L, 8L, 9L, 10L), first.sequences);
        first.socket.abort();
        await(() -> hub.active() == 0);
        while (ledger.matches().getFirst().cycle() == 1) {
            long cursor = ledger.cursor("demo");
            assertTrue(cursor < 300);
            var current = ledger.matches().getFirst().innings().getLast();
            var out = current.freeHit() ? null : Outcome.Dismissal.BOWLED;
            ledger.append("demo", cursor, UUID.randomUUID(), new Outcome(0, Outcome.Extra.NONE, 0, out));
        }
        for (int i = 0; i < 80; i++) tick();
        var fans = new ArrayList<Fan>();
        for (int i = 0; i < 8; i++) {
            fans.add(new Fan(10));
            tick();
        }
        tick();
        var expected = ledger.after("demo", 10).stream().map(MatchLedger.Ball::seq).toList();
        await(() -> fans.stream().allMatch(f -> f.ready && f.sequences.size() >= expected.size()));
        for (var fan : fans) {
            assertEquals(expected, fan.sequences);
            assertEquals(2, fan.last.get("ball").get("cycle").asInt());
            assertEquals(ledger.matches().getFirst().innings().getFirst().runs(),
                    fan.last.get("innings").get(0).get("runs").asInt());
        }
    }

    private String post(String path, String token, Map<String, Object> input, int expected) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/" + path))
                .timeout(java.time.Duration.ofSeconds(8))
                .header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = client.send(request.POST(HttpRequest.BodyPublishers.ofString(
                json.writeValueAsString(input))).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expected, response.statusCode());
        return response.body();
    }

    private String signup(String name) throws Exception {
        return json.readTree(post("auth/signup", null, Map.of("email", name + "@example.org",
                "name", name, "password", UUID.randomUUID().toString()), 200)).get("token").asString();
    }

    @Test @Order(4)
    void chatAlongsideScoringWithStubbedApprovals() throws Exception {
        var health = client.send(HttpRequest.newBuilder(URI.create(
                "http://127.0.0.1:" + port + "/api/health")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, health.statusCode());
        assertEquals("{\"status\":\"ok\"}", health.body());
        var a = signup("alpha");
        var b = signup("bravo");
        String chat = "matches/demo/chat";
        long start = ledger.cursor("demo");
        var left = new Fan(start);
        var right = new Fan(start);
        await(() -> left.ready && right.ready);
        post(chat, null, Map.of("text", "Hello"), 403);
        post(chat, b, Map.of("text", "You idiot"), 422);
        doThrow(new ChatModeration.Unavailable()).when(moderation).isAllowed("Missing provider");
        post(chat, b, Map.of("text", "Missing provider"), 503);
        // Stub only the allow decision. Use actual Spring security, database and socket writers.
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return true;
        }).when(moderation).isAllowed("Good bowling");
        var pick = Map.<String, Object>of("innings", 2, "over", 20, "bucket", "0-5");
        post("matches/demo/predictions", a, pick, 201);
        post("matches/demo/predictions", a, pick, 409);
        for (int i = 0; i < 5; i++) {
            post(chat, a, Map.of("text", "Good bowling"), 201);
            if (i == 2) tick();
        }
        post(chat, a, Map.of("text", "Good bowling"), 429);
        post(chat, b, Map.of("text", "Good bowling"), 201);
        tick();
        for (var fan : List.of(left, right)) {
            await(() -> fan.chats.size() >= 6 && fan.sequences.size() >= 2);
            assertEquals(Collections.nCopies(6, "Good bowling"), fan.chats);
            assertEquals(List.of(start + 1, start + 2), fan.sequences);
        }
        assertEquals(Collections.nCopies(6, "Good bowling"), db.queryForList("SELECT text FROM chat_messages", String.class));
        post("auth/logout", a, Map.of(), 204);
        post(chat, a, Map.of("text", "Good bowling"), 401);
    }
}
