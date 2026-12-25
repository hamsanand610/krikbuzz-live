package com.krikbuzz.live.chat;

import com.krikbuzz.live.scoring.CommittedChat;
import com.krikbuzz.live.scoring.MatchLedger;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {
    public record ChatMessage(String type, UUID id, String matchId, String name, String text, long createdAt) {}

    public static class RateLimited extends RuntimeException {}
    public static class Moderated extends RuntimeException {}
    public static class InvalidMessage extends RuntimeException {}

    private static final int MAX_PER_WINDOW = 5;
    private static final long WINDOW_NANOS = 10_000_000_000L;

    private final JdbcTemplate db;
    private final MatchLedger ledger;
    private final ChatModeration moderation;
    private final ApplicationEventPublisher events;
    private final Map<UUID, Deque<Long>> windows = new ConcurrentHashMap<>();

    public ChatService(JdbcTemplate db, MatchLedger ledger, ChatModeration moderation,
                       ApplicationEventPublisher events) {
        this.db = db;
        this.ledger = ledger;
        this.moderation = moderation;
        this.events = events;
    }

    boolean checkRateLimit(UUID accountId, long nowNanos) {
        if (windows.size() > 4096 && !windows.containsKey(accountId)) windows.clear();
        Deque<Long> q = windows.computeIfAbsent(accountId, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && nowNanos - q.peekFirst() >= WINDOW_NANOS) q.pollFirst();
            if (q.size() >= MAX_PER_WINDOW) return false;
            q.addLast(nowNanos);
            return true;
        }
    }

    @Transactional
    public ChatMessage post(String matchId, UUID accountId, String displayName, String rawText) {
        if (rawText == null) throw new InvalidMessage();
        String text = rawText.strip();
        if (text.isEmpty() || text.length() > 500) throw new InvalidMessage();
        ledger.latestCycle(matchId);

        if (!checkRateLimit(accountId, System.nanoTime())) throw new RateLimited();
        if (!moderation.isAllowed(text)) throw new Moderated();

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        db.update("""
                INSERT INTO chat_messages(id, match_id, account_id, display_name, text, created_at)
                VALUES (?,?,?,?,?,?)
                """, id, matchId, accountId, displayName, text, Timestamp.from(now));

        var payload = new ChatMessage("chat", id, matchId, displayName, text, now.toEpochMilli());
        events.publishEvent(new CommittedChat(matchId, payload));
        return payload;
    }

    @Transactional(readOnly = true)
    public List<ChatMessage> recent(String matchId) {
        ledger.latestCycle(matchId);
        var rows = db.query("""
                SELECT id, match_id, display_name, text, created_at
                FROM chat_messages
                WHERE match_id=?
                ORDER BY created_at DESC
                LIMIT 50
                """, (r, i) -> new ChatMessage(
                "chat",
                UUID.fromString(r.getString(1)),
                r.getString(2),
                r.getString(3),
                r.getString(4),
                r.getTimestamp(5).getTime()
        ), matchId);
        Collections.reverse(rows);
        return rows;
    }
}
