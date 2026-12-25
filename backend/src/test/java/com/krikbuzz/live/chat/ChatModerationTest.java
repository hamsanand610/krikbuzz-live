package com.krikbuzz.live.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ChatModerationTest {
    @Test
    void missingKeyFailsClosedAndBlocksAbuse() {
        var mod = new ChatModeration("", "", new ObjectMapper());
        assertThrows(ChatModeration.Unavailable.class, () -> mod.isAllowed("Great bowling"));
        assertFalse(mod.isAllowed("You are a fucking idiot"));
        assertFalse(mod.isAllowed("sh1t team"));
    }

    @Test
    void timeoutFailsClosedWithHeaderOnlyCredential() {
        String placeholder = UUID.randomUUID().toString();
        var mod = new ChatModeration(placeholder, "gemini-fixture", new ObjectMapper()) {
            @Override
            java.net.http.HttpResponse<String> send(java.net.http.HttpRequest request) throws java.io.IOException {
                assertFalse(request.uri().toString().contains(placeholder));
                assertTrue(request.headers().firstValue("x-goog-api-key").orElseThrow().equals(placeholder));
                assertTrue(request.timeout().isPresent());
                throw new java.net.http.HttpTimeoutException("test deadline");
            }
        };
        assertThrows(ChatModeration.Unavailable.class, () -> mod.isAllowed("Good bowling"));
    }

    @Test
    void requiresOneCompletedModelVerdict() {
        var mod = new ChatModeration("", "", new ObjectMapper());
        String ok = """
                {"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":"ALLOW"}]}}]}
                """;
        assertTrue(mod.verdict(200, ok));
        assertFalse(mod.verdict(200, ok.replace("ALLOW", "BLOCK")));
        for (var body : java.util.List.of("invalid", "{}", "null", ok + ok, ok.replace("STOP", "MAX_TOKENS"),
                ok.replace("ALLOW", "ALLOW please"), ok.replace("model", "user"))) {
            assertThrows(ChatModeration.Unavailable.class, () -> mod.verdict(200, body));
        }
        for (int status : new int[] {408, 429, 500}) {
            assertThrows(ChatModeration.Unavailable.class, () -> mod.verdict(status, ok));
        }
    }

    @Test
    void enforcesFiveMessagesPerTenSeconds() {
        var chat = new ChatService(null, null, new ChatModeration("", "", new ObjectMapper()), null, null);
        UUID fan = UUID.randomUUID();
        long t0 = 100_000_000_000L;
        for (int i = 0; i < 5; i++) {
            assertTrue(chat.checkRateLimit(fan, t0 + i * 1_000_000L));
        }
        for (int i = 1; i < 4096; i++) assertTrue(chat.checkRateLimit(UUID.randomUUID(), t0));
        assertFalse(chat.checkRateLimit(UUID.randomUUID(), t0 + 5_000_000L));
        assertFalse(chat.checkRateLimit(fan, t0 + 5_000_000L));
        assertTrue(chat.checkRateLimit(UUID.randomUUID(), t0 + 10_000_000_000L));
        assertTrue(chat.checkRateLimit(fan, t0 + 10_000_000_001L));
    }
}
