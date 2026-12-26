package com.krikbuzz.live.ai;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CommentaryRepository {
    public record CommentaryRow(long seq, String status, int attempts, String text, String provider) {}
    public record PendingJob(String matchId, long seq, int attempts) {}
    public record StatusCounts(long totalDeliveries, long ready, long pending, long failed, long missing) {}

    private final JdbcTemplate db;

    public CommentaryRepository(JdbcTemplate db) {
        this.db = db;
    }

    public void enqueue(String matchId, long seq) {
        db.update("""
                INSERT INTO delivery_commentary(match_id, seq, status, attempts, next_retry_at)
                VALUES (?, ?, 'PENDING', 0, now())
                ON CONFLICT (match_id, seq) DO NOTHING
                """, matchId, seq);
    }

    public List<PendingJob> pending(int limit) {
        return db.query("""
                WITH claimed AS (
                    SELECT match_id, seq FROM delivery_commentary
                    WHERE status IN ('PENDING', 'FAILED')
                      AND next_retry_at <= now()
                      AND updated_at <= now() - interval '6 seconds'
                    ORDER BY next_retry_at ASC, seq DESC
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE delivery_commentary d
                SET next_retry_at = now() + interval '20 seconds', updated_at = now()
                FROM claimed c
                WHERE d.match_id = c.match_id AND d.seq = c.seq
                RETURNING d.match_id, d.seq, d.attempts
                """, (r, i) -> new PendingJob(r.getString(1), r.getLong(2), r.getInt(3)), limit);
    }

    public int backfillMissingDeliveries(String matchId, int limit) {
        return db.update("""
                INSERT INTO delivery_commentary(match_id, seq, status, attempts, next_retry_at)
                SELECT d.match_id, d.seq, 'PENDING', 0, now()
                FROM deliveries d
                LEFT JOIN delivery_commentary c ON c.match_id = d.match_id AND c.seq = d.seq
                WHERE d.match_id = ? AND c.seq IS NULL
                ORDER BY d.seq DESC
                LIMIT ?
                ON CONFLICT (match_id, seq) DO NOTHING
                """, matchId, limit);
    }

    public List<CommentaryRow> recentReady(String matchId, int limit) {
        return db.query("""
                SELECT seq, status, attempts, commentary, provider
                FROM delivery_commentary
                WHERE match_id = ? AND status = 'READY'
                ORDER BY seq DESC
                LIMIT ?
                """, (r, i) -> new CommentaryRow(
                r.getLong(1), r.getString(2), r.getInt(3), r.getString(4), r.getString(5)),
                matchId, limit);
    }

    public void resetToPending(String matchId, long seq, String reason) {
        db.update("""
                UPDATE delivery_commentary
                SET status = 'PENDING', attempts = 0, commentary = NULL, provider = NULL,
                    next_retry_at = now(), last_error = ?, updated_at = now()
                WHERE match_id = ? AND seq = ?
                """, reason, matchId, seq);
    }

    public boolean markReady(String matchId, long seq, String commentary, String provider) {
        int updated = db.update("""
                UPDATE delivery_commentary
                SET status = 'READY', attempts = attempts + 1, commentary = ?, provider = ?,
                    last_error = NULL, updated_at = now()
                WHERE match_id = ? AND seq = ? AND status <> 'READY'
                """, commentary, provider, matchId, seq);
        return updated > 0;
    }

    public void markRetryOrFailed(String matchId, long seq, int nextAttempts, String reason) {
        String nextStatus = nextAttempts >= 5 ? "FAILED" : "PENDING";
        int delaySeconds = nextAttempts >= 5 ? 60 : Math.min(32, 1 << Math.min(nextAttempts, 5));
        db.update("""
                UPDATE delivery_commentary
                SET status = ?, attempts = ?, last_error = ?,
                    next_retry_at = now() + (? * interval '1 second'), updated_at = now()
                WHERE match_id = ? AND seq = ? AND status <> 'READY'
                """, nextStatus, nextAttempts, reason, delaySeconds, matchId, seq);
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

    public StatusCounts counts(String matchId) {
        long deliveries = db.queryForObject("SELECT count(*) FROM deliveries WHERE match_id = ?", Long.class, matchId);
        return db.queryForObject("""
                SELECT count(*) FILTER (WHERE status = 'READY'),
                       count(*) FILTER (WHERE status = 'PENDING'),
                       count(*) FILTER (WHERE status = 'FAILED')
                FROM delivery_commentary WHERE match_id = ?
                """, (r, i) -> {
            long ready = r.getLong(1);
            long pending = r.getLong(2);
            long failed = r.getLong(3);
            long missing = Math.max(0, deliveries - ready - pending - failed);
            return new StatusCounts(deliveries, ready, pending, failed, missing);
        }, matchId);
    }
}
