package com.krikbuzz.live.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ChatModerationTest {
    @Test
    void allowsNormalCricketChatAndBlocksAbuse() {
        var mod = new ChatModeration("", new ObjectMapper());
        assertTrue(mod.isAllowed("What a massive six by Veyan!"));
        assertTrue(mod.isAllowed("Tight over from Orin, great bowling"));
        assertFalse(mod.isAllowed("You are a fucking idiot"));
        assertFalse(mod.isAllowed("sh1t team"));
    }

    @Test
    void enforcesFiveMessagesPerTenSeconds() {
        var chat = new ChatService(null, null, new ChatModeration("", new ObjectMapper()), null);
        UUID fan = UUID.randomUUID();
        long t0 = 100_000_000_000L;
        for (int i = 0; i < 5; i++) {
            assertTrue(chat.checkRateLimit(fan, t0 + i * 1_000_000L));
        }
        assertFalse(chat.checkRateLimit(fan, t0 + 5_000_000L));
        assertTrue(chat.checkRateLimit(fan, t0 + 10_000_000_001L));
    }
}
