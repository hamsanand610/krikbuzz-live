package com.krikbuzz.live.predictions;

import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.MatchLedger;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class Predictions {
    public record Prediction(UUID id, String matchId, int cycle, int innings, int over,
                             String bucket, Integer actualRuns, Integer points) {}
    public record LeaderboardEntry(int rank, String name, int points, int predictions, int exactHits) {}

    public static class OverLocked extends RuntimeException {}
    public static class AlreadyPredicted extends RuntimeException {}
    public static class InvalidPrediction extends RuntimeException {}

    private static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
    private final JdbcTemplate db;
    private final MatchLedger ledger;

    public Predictions(JdbcTemplate db, MatchLedger ledger) {
        this.db = db;
        this.ledger = ledger;
    }

    public static int bucketIndex(String bucket) {
        int idx = BUCKETS.indexOf(bucket);
        if (idx < 0) throw new InvalidPrediction();
        return idx;
    }

    public static String bucketForRuns(int runs) {
        if (runs <= 5) return "0-5";
        if (runs <= 10) return "6-10";
        return "11+";
    }

    public static int scorePoints(String predictedBucket, int actualRuns) {
        int diff = Math.abs(bucketIndex(predictedBucket) - bucketIndex(bucketForRuns(actualRuns)));
        if (diff == 0) return 10;
        if (diff == 1) return 3;
        return 0;
    }

    @Transactional
    public Prediction submit(String matchId, UUID accountId, int innings, int over, String bucket) {
        bucketIndex(bucket);
        if (innings < 1 || innings > 2 || over < 1) throw new InvalidPrediction();
        int cycle = ledger.latestCycle(matchId);
        var state = ledger.cycleState(matchId, cycle);
        if (over > state.overs()) throw new InvalidPrediction();

        var cur = state.frames().getLast();
        if (cur.complete() || innings < cur.innings()) throw new OverLocked();
        if (innings == cur.innings()) {
            int completedOvers = cur.legalBalls() / 6;
            if (over <= completedOvers) throw new OverLocked();
            if (over == completedOvers + 1) {
                var balls = ledger.cycleHistory(matchId, cycle);
                int legalInInnings = 0;
                for (var b : balls) {
                    if (b.innings() == innings) {
                        int ballOver = (legalInInnings / 6) + 1;
                        if (ballOver == over) throw new OverLocked();
                        if (b.legal()) legalInInnings++;
                    }
                }
            }
        }

        UUID id = UUID.randomUUID();
        try {
            db.update("""
                    INSERT INTO predictions(id, match_id, cycle, innings_no, over_no, account_id, bucket)
                    VALUES (?,?,?,?,?,?,?)
                    """, id, matchId, cycle, innings, over, accountId, bucket);
        } catch (DuplicateKeyException dup) {
            throw new AlreadyPredicted();
        }
        return new Prediction(id, matchId, cycle, innings, over, bucket, null, null);
    }

    @Transactional
    public void scoreCompletedOvers(String matchId, int cycle) {
        var pending = db.query("""
                SELECT DISTINCT innings_no, over_no FROM predictions
                WHERE match_id=? AND cycle=? AND points IS NULL
                """, (r, i) -> new int[] { r.getInt(1), r.getInt(2) }, matchId, cycle);
        if (pending.isEmpty()) return;

        var state = ledger.cycleState(matchId, cycle);
        var balls = ledger.cycleHistory(matchId, cycle);

        Map<Integer, Integer> runsByKey = new HashMap<>();
        Map<Integer, Integer> legalByInnings = new HashMap<>();
        for (var b : balls) {
            int inn = b.innings();
            int priorLegal = legalByInnings.getOrDefault(inn, 0);
            int overNo = (priorLegal / 6) + 1;
            int key = inn * 100 + overNo;
            runsByKey.merge(key, b.runs(), Integer::sum);
            if (b.legal()) legalByInnings.put(inn, priorLegal + 1);
        }

        for (int[] target : pending) {
            int inn = target[0];
            int overNo = target[1];
            var frame = state.frames().size() >= inn ? state.frames().get(inn - 1) : null;
            if (frame == null) continue;
            boolean overDone = frame.complete() || frame.legalBalls() >= overNo * 6;
            if (!overDone) continue;

            int actualRuns = runsByKey.getOrDefault(inn * 100 + overNo, 0);
            var rows = db.query("""
                    SELECT id, bucket FROM predictions
                    WHERE match_id=? AND cycle=? AND innings_no=? AND over_no=? AND points IS NULL
                    """, (r, i) -> Map.entry(UUID.fromString(r.getString(1)), r.getString(2)),
                    matchId, cycle, inn, overNo);
            for (var row : rows) {
                int pts = scorePoints(row.getValue(), actualRuns);
                db.update("UPDATE predictions SET actual_runs=?, points=? WHERE id=?",
                        actualRuns, pts, row.getKey());
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDelivery(CommittedDelivery event) {
        scoreCompletedOvers(event.matchId(), event.ball().cycle());
    }

    @Transactional
    public List<LeaderboardEntry> leaderboard(String matchId) {
        int cycle = ledger.latestCycle(matchId);
        scoreCompletedOvers(matchId, cycle);
        var rows = db.query("""
                SELECT a.display_name,
                       COALESCE(SUM(p.points), 0) AS total_points,
                       COUNT(p.id) AS total_predictions,
                       COUNT(*) FILTER (WHERE p.points = 10) AS exact_hits
                FROM predictions p
                JOIN accounts a ON a.id = p.account_id
                WHERE p.match_id=? AND p.cycle=?
                GROUP BY a.id, a.display_name
                ORDER BY total_points DESC, exact_hits DESC, total_predictions ASC, a.display_name ASC
                LIMIT 50
                """, (r, i) -> new Object[] {
                r.getString(1), r.getInt(2), r.getInt(3), r.getInt(4)
        }, matchId, cycle);
        List<LeaderboardEntry> result = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            result.add(new LeaderboardEntry(i + 1, (String) row[0], (int) row[1], (int) row[2], (int) row[3]));
        }
        return result;
    }

    @Transactional
    public List<Prediction> mine(String matchId, UUID accountId) {
        int cycle = ledger.latestCycle(matchId);
        scoreCompletedOvers(matchId, cycle);
        return db.query("""
                SELECT id, match_id, cycle, innings_no, over_no, bucket, actual_runs, points
                FROM predictions
                WHERE match_id=? AND cycle=? AND account_id=?
                ORDER BY innings_no DESC, over_no DESC
                """, (r, i) -> new Prediction(
                UUID.fromString(r.getString(1)),
                r.getString(2),
                r.getInt(3),
                r.getInt(4),
                r.getInt(5),
                r.getString(6),
                r.getObject(7, Integer.class),
                r.getObject(8, Integer.class)
        ), matchId, cycle, accountId);
    }
}
