package com.krikbuzz.live.ai;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CommentaryRepository {
    public record CommentaryRow(long seq, String status, int attempts, String text, String provider) {}
    public record PendingJob(String matchId, long seq, int attempts) {}

    private final JdbcTemplate db;

    public CommentaryRepository(JdbcTemplate db) {
        this.db = db;
    }

    public void enqueue(String matchId, long seq) {
        db.update("""
                INSERT INTO delivery_commentary(match_id, seq, status, attempts)
                VALUES (?, ?, 'PENDING', 0)
                ON CONFLICT (match_id, seq) DO NOTHING
                """, matchId, seq);
    }

    public List<PendingJob> pending(int limit) {
        return db.query("""
                SELECT match_id, seq, attempts FROM delivery_commentary
                WHERE status = 'PENDING' AND attempts < 3
                ORDER BY seq DESC
                LIMIT ?
                """, (r, i) -> new PendingJob(r.getString(1), r.getLong(2), r.getInt(3)), limit);
    }

    public void backfillMissingDeliveries(String matchId, int limit) {
        db.update("""
                INSERT INTO delivery_commentary(match_id, seq, status, attempts)
                SELECT d.match_id, d.seq, 'PENDING', 0
                FROM deliveries d
                LEFT JOIN delivery_commentary c ON c.match_id = d.match_id AND c.seq = d.seq
                WHERE d.match_id = ? AND c.seq IS NULL
                ORDER BY d.seq DESC
                LIMIT ?
                ON CONFLICT (match_id, seq) DO NOTHING
                """, matchId, limit);
    }

    public void markReady(String matchId, long seq, String commentary, String provider) {
        db.update("""
                UPDATE delivery_commentary
                SET status = 'READY', attempts = attempts + 1, commentary = ?, provider = ?, updated_at = now()
                WHERE match_id = ? AND seq = ? AND status <> 'READY'
                """, commentary, provider, matchId, seq);
    }

    public void markRetryOrFailed(String matchId, long seq, int nextAttempts) {
        String nextStatus = nextAttempts >= 3 ? "FAILED" : "PENDING";
        db.update("""
                UPDATE delivery_commentary
                SET status = ?, attempts = ?, updated_at = now()
                WHERE match_id = ? AND seq = ? AND status <> 'READY'
                """, nextStatus, nextAttempts, matchId, seq);
    }

    public List<CommentaryRow> readyAfter(String matchId, long since) {
        return db.query("""
                SELECT seq, status, attempts, commentary, provider
                FROM delivery_commentary
                WHERE match_id = ? AND seq > ? AND status = 'READY'
                ORDER BY seq
                LIMIT 384
                """, (r, i) -> new CommentaryRow(
                r.getLong(1), r.getString(2), r.getInt(3), r.getString(4), r.getString(5)),
                matchId, since);
    }
}
