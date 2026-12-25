package com.krikbuzz.live.chat;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.live.ai.AiProvider;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChatModerationTest {
    private static AiProvider stub(String verdict, boolean fail) {
        return new AiProvider() {
            @Override public String name() { return "stub"; }
            @Override public boolean isAvailable() { return !fail; }
            @Override public String generateCommentary(CommentaryPrompt p, int a) { throw new UnsupportedOperationException(); }
            @Override public String answerQuestion(String q, String f, String g) { throw new UnsupportedOperationException(); }
            @Override public String moderateMessage(String t) {
                if (fail) throw new RuntimeException("offline");
                return verdict;
            }
        };
    }

    @Test
    void providerOutageFailsClosedAndDeterministicAbuseBlocksImmediately() {
        var mod = new ChatModeration(stub("ALLOW", true));
        assertThrows(ChatModeration.Unavailable.class, () -> mod.isAllowed("Great bowling"));
        assertFalse(mod.isAllowed("You are a fucking idiot"));
        assertFalse(mod.isAllowed("sh1t team"));
        assertFalse(mod.isAllowed("f\u200Buck you"));
        assertFalse(mod.isAllowed("poda naaye"));
        assertFalse(mod.isAllowed("தேவிடியா"));
    }

    @Test
    void enforcesStrictAllowOrBlockVerdict() {
        assertTrue(new ChatModeration(stub("ALLOW", false)).isAllowed("Poor shot selection, needs to rotate strike"));
        assertFalse(new ChatModeration(stub("BLOCK", false)).isAllowed("subtle harassment example"));
        assertThrows(ChatModeration.Unavailable.class, () -> new ChatModeration(stub("ALLOW please", false)).isAllowed("hi"));
        assertThrows(ChatModeration.Unavailable.class, () -> new ChatModeration(stub("", false)).isAllowed("hi"));
        assertThrows(ChatModeration.Unavailable.class, () -> new ChatModeration(stub(null, false)).isAllowed("hi"));
    }

    @Test
    void enforcesFiveMessagesPerTenSeconds() {
        var chat = new ChatService(null, null, new ChatModeration(stub("ALLOW", false)), null, null);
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
