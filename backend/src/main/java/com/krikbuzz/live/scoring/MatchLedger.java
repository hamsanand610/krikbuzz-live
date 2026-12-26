package com.krikbuzz.live.scoring;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import java.util.random.RandomGenerator;
import java.util.function.Function;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchLedger {
    public record Ball(long seq, int cycle, int innings, String striker, String nonStriker, String bowler,
                Outcome outcome, int runs, boolean legal) {}
    record Batting(int innings, String player, int runs, int balls, int fours, int sixes, BigDecimal strikeRate) {}
    record Bowling(int innings, String player, int conceded, int balls, int wickets, BigDecimal economy) {}
    record Match(String id, int cycle, int overs, long lastSeq, List<Score.Team> teams,
                 List<Score.Frame> innings, Score.Result result, List<Batting> batting,
                 List<Bowling> bowling, List<Ball> lastSix) {}

    private final JdbcTemplate db;

    private final ApplicationEventPublisher events;

    public record OverEnded(String matchId, int cycle, int innings, int over, int runs) {}

    public MatchLedger(JdbcTemplate db, ApplicationEventPublisher events) {
        this.db = db;
        this.events = events;
    }

    private Ball readBall(ResultSet row, int index) throws SQLException {
        String out = row.getString("dismissal");
        Outcome outcome = new Outcome(row.getInt("bat"), Outcome.Extra.valueOf(row.getString("extra")),
                row.getInt("additional"), out == null ? null : Outcome.Dismissal.valueOf(out));
        return new Ball(row.getLong("seq"), row.getInt("cycle"), row.getInt("innings_no"),
                row.getString("striker"), row.getString("partner"), row.getString("bowler"),
                outcome, outcome.total(), outcome.legal());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Ball> after(String id, long since) {
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM matches WHERE id=?)",
                Boolean.class, id))) throw new UnknownMatch();
        return db.query("SELECT * FROM deliveries WHERE match_id=? AND seq>? ORDER BY seq",
                this::readBall, id, since);
    }

    record StoredBall(Ball ball, long recordedAt) {}

    long cursor(String id) {
        return db.queryForObject("SELECT coalesce((SELECT last_seq FROM matches WHERE id=?), -1)",
                Long.class, id);
    }

    // Rebuild only the partial cycle at the reconnect cursor. Never hold a connection during sends.
    long cycleStart(String id, long since) {
        if (since == 0) return 0;
        return db.queryForObject("""
                SELECT min(seq)-1 FROM deliveries WHERE match_id=? AND cycle=(
                    SELECT cycle FROM deliveries WHERE match_id=? AND seq=?)
                """, Long.class, id, id, since);
    }

    // Roster queries share one connection even when all fans enter a new cycle together.
    @Transactional(readOnly = true)
    public Score newScore(String id, int cycle) {
        return new Score(teams(id, cycle), db.queryForObject(
                "SELECT overs FROM matches WHERE id=?", Integer.class, id));
    }

    List<StoredBall> page(String id, long cursor) {
        return db.query("""
                SELECT * FROM deliveries WHERE match_id=? AND seq>? ORDER BY seq LIMIT 32
                """, (row, index) -> new StoredBall(readBall(row, index),
                row.getTimestamp("recorded_at").getTime()), id, cursor);
    }

    public static class UnknownMatch extends RuntimeException {}

    public record InningsInfo(int innings, int legalBalls, boolean complete) {}
    public record CycleState(int overs, List<InningsInfo> frames) {}
    public record PlayerStat(String id, String name, String role, String teamName, int innings,
                             int batRuns, int batBalls, int fours, int sixes, BigDecimal strikeRate,
                             int bowlWickets, int bowlConceded, int bowlBalls, BigDecimal economy) {}
    public record InningsDetail(int innings, String teamName, int runs, int wickets, int legalBalls,
                                String overs, int remainingBalls, Integer target, Integer remainingRuns,
                                BigDecimal currentRate, BigDecimal requiredRate,
                                String strikerName, String nonStrikerName, String bowlerName, boolean complete) {}
    public record BallSummary(long seq, int innings, String overLabel, String bowlerName, String strikerName,
                              int runs, int bat, String extra, String dismissal) {}
    public record AskContext(String matchId, int cycle, int overs, String resultText,
                             List<InningsDetail> innings, List<PlayerStat> players,
                             List<BallSummary> history) {}

    public int latestCycle(String id) {
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM matches WHERE id=?)",
                Boolean.class, id))) throw new UnknownMatch();
        return latest(id);
    }

    @Transactional(readOnly = true)
    public CycleState cycleState(String id, int cycle) {
        var teams = teams(id, cycle);
        int overs = db.queryForObject("SELECT overs FROM matches WHERE id=?", Integer.class, id);
        Score score = replay(teams, overs, history(id, cycle));
        var frames = score.innings().stream()
                .map(f -> new InningsInfo(f.innings(), f.legalBalls(), f.complete()))
                .toList();
        return new CycleState(overs, frames);
    }

    @Transactional(readOnly = true)
    public List<Ball> cycleHistory(String id, int cycle) {
        return history(id, cycle);
    }

    private List<Score.Team> teams(String id, int cycle) {
        return db.query("""
                SELECT t.id,t.name FROM innings i JOIN teams t ON t.id=i.team
                WHERE i.match_id=? AND i.cycle=? ORDER BY i.number
                """, (row, n) -> {
            String team = row.getString("id");
            var players = db.query("""
                    SELECT p.* FROM playing_xi x JOIN players p ON p.id=x.player
                    WHERE x.match_id=? AND x.cycle=? AND x.team=? ORDER BY x.position
                    """, (p, i) -> new Score.Player(p.getString("id"), p.getString("name"),
                    p.getString("role")), id, cycle, team);
            return new Score.Team(team, row.getString("name"), players);
        }, id, cycle);
    }

    private List<Ball> history(String id, int cycle) {
        return db.query("SELECT * FROM deliveries WHERE match_id=? AND cycle=? ORDER BY seq",
                this::readBall, id, cycle);
    }

    private Score replay(List<Score.Team> teams, int overs, List<Ball> balls) {
        Score score = new Score(teams, overs);
        for (var ball : balls) {
            var frame = score.current();
            if (frame.innings() != ball.innings() || !ball.striker().equals(frame.striker())
                    || !ball.nonStriker().equals(frame.nonStriker()) || !ball.bowler().equals(frame.bowler())) {
                throw new IllegalStateException("Delivery participants disagree with the scorecard");
            }
            score.play(ball.outcome());
        }
        return score;
    }

    private int latest(String id) {
        return db.queryForObject("SELECT max(cycle) FROM match_cycles WHERE match_id=?", Integer.class, id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AskContext askContext(String id) {
        int cycle = latest(id);
        return askContextForCycle(id, cycle);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AskContext askContextForCycle(String id, int cycle) {
        Integer overs = db.queryForObject("SELECT overs FROM matches WHERE id=?", Integer.class, id);
        if (overs == null) throw new UnknownMatch();
        var teams = teams(id, cycle);
        if (teams.isEmpty()) throw new UnknownMatch();
        var balls = history(id, cycle);
        var score = replay(teams, overs, balls);
        var bat = batting(id, cycle);
        var bowl = bowling(id, cycle);

        Map<String, String> playerNames = new HashMap<>();
        Map<String, String> teamNames = new HashMap<>();
        for (var t : teams) {
            teamNames.put(t.id(), t.name());
            for (var p : t.players()) {
                playerNames.put(p.id(), p.name());
            }
        }
        var frames = score.innings().stream().map(f -> new InningsDetail(
                f.innings(), teamNames.getOrDefault(f.team(), f.team()), f.runs(), f.wickets(),
                f.legalBalls(), f.overs(), f.remainingBalls(), f.target(), f.remainingRuns(),
                f.currentRate(), f.requiredRate(),
                playerNames.get(f.striker()), playerNames.get(f.nonStriker()), playerNames.get(f.bowler()),
                f.complete())).toList();

        List<PlayerStat> stats = new ArrayList<>();
        for (var f : score.innings()) {
            for (var t : teams) {
                for (var p : t.players()) {
                    var b = bat.stream()
                            .filter(x -> x.innings() == f.innings() && x.player().equals(p.id()))
                            .findFirst().orElse(null);
                    var o = bowl.stream()
                            .filter(x -> x.innings() == f.innings() && x.player().equals(p.id()))
                            .findFirst().orElse(null);
                    if (b != null || o != null) {
                        stats.add(new PlayerStat(p.id(), p.name(), p.role(), t.name(), f.innings(),
                                b == null ? 0 : b.runs(), b == null ? 0 : b.balls(),
                                b == null ? 0 : b.fours(), b == null ? 0 : b.sixes(),
                                b == null ? null : b.strikeRate(),
                                o == null ? 0 : o.wickets(), o == null ? 0 : o.conceded(),
                                o == null ? 0 : o.balls(), o == null ? null : o.economy()));
                    }
                }
            }
        }

        Map<Integer, Integer> legalCount = new HashMap<>();
        List<BallSummary> summaries = new ArrayList<>(balls.size());
        for (var b : balls) {
            int prior = legalCount.getOrDefault(b.innings(), 0);
            String label = (prior / 6) + "." + ((prior % 6) + 1);
            if (b.legal()) legalCount.put(b.innings(), prior + 1);
            summaries.add(new BallSummary(b.seq(), b.innings(), label,
                    playerNames.getOrDefault(b.bowler(), b.bowler()),
                    playerNames.getOrDefault(b.striker(), b.striker()),
                    b.runs(), b.outcome().bat(), b.outcome().extra().name(),
                    b.outcome().dismissal() == null ? null : b.outcome().dismissal().name()));
        }

        String resText = null;
        var res = score.result();
        if ("COMPLETE".equals(res.state())) {
            if (res.winner() == null) resText = "Match tied";
            else if (res.marginRuns() != null) resText = teamNames.get(res.winner()) + " won by " + res.marginRuns() + " runs";
            else if (res.marginWickets() != null) resText = teamNames.get(res.winner()) + " won by " + res.marginWickets() + " wickets";
        }
        return new AskContext(id, cycle, overs, resText, frames, stats, summaries);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Match> matches() {
        return db.query("SELECT * FROM matches ORDER BY id", (row, n) -> {
            String id = row.getString("id");
            int overs = row.getInt("overs");
            int cycle = latest(id);
            var teams = teams(id, cycle);
            var balls = history(id, cycle);
            var score = replay(teams, overs, balls);
            return new Match(id, cycle, overs, row.getLong("last_seq"), teams, score.innings(), score.result(),
                    batting(id, cycle), bowling(id, cycle), balls.subList(Math.max(0, balls.size() - 6), balls.size()));
        });
    }

    private List<Batting> batting(String id, int cycle) {
        return db.query("""
                SELECT * FROM batting_statistics WHERE match_id=? AND cycle=? ORDER BY innings_no,player
                """, (r, i) -> new Batting(r.getInt("innings_no"), r.getString("player"),
                r.getInt("runs"), r.getInt("balls"), r.getInt("fours"), r.getInt("sixes"),
                Score.rate(r.getLong("runs"), r.getLong("balls"), 100)), id, cycle);
    }

    private List<Bowling> bowling(String id, int cycle) {
        return db.query("""
                SELECT * FROM bowling_statistics WHERE match_id=? AND cycle=? ORDER BY innings_no,player
                """, (r, i) -> new Bowling(r.getInt("innings_no"), r.getString("player"),
                r.getInt("conceded"), r.getInt("balls"), r.getInt("wickets"),
                Score.rate(r.getLong("conceded"), r.getLong("balls"), 6)), id, cycle);
    }

    private void nextCycle(String id, int cycle) {
        db.update("INSERT INTO match_cycles VALUES (?,?)", id, cycle);
        db.update("""
                INSERT INTO innings SELECT match_id,cycle+1,number,team FROM innings
                WHERE match_id=? AND cycle=?
                """, id, cycle - 1);
        db.update("""
                INSERT INTO playing_xi SELECT match_id,cycle+1,team,position,player FROM playing_xi
                WHERE match_id=? AND cycle=?
                """, id, cycle - 1);
    }

    /** Internal command. A stable event ID handles retries; the cursor rejects stale writers. */
    @Transactional
    public long append(String id, long expectedSeq, UUID eventId, Outcome outcome) {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(outcome);
        long last = db.queryForObject("SELECT last_seq FROM matches WHERE id=? FOR UPDATE", Long.class, id);
        var prior = db.query("SELECT * FROM deliveries WHERE match_id=? AND event_id=?",
                this::readBall, id, eventId);
        if (!prior.isEmpty()) {
            if (!prior.getFirst().outcome().equals(outcome)) throw new IllegalArgumentException("Event conflict");
            return prior.getFirst().seq();
        }
        if (last != expectedSeq) throw new IllegalStateException("Stale cursor");
        return recordBall(id, last, eventId, frame -> outcome).seq();
    }

    @Transactional(timeout = 5)
    public CommittedDelivery simulateDue(RandomGenerator random) {
        // The claim, cursor and delivery commit together. Skip a busy writer and
        // discard missed time during downtime instead of generating a burst.
        var claim = db.query("""
                WITH due AS (
                    SELECT id FROM matches WHERE id='demo' AND next_delivery_at <= statement_timestamp()
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE matches m SET next_delivery_at =
                    CASE WHEN m.next_delivery_at < statement_timestamp() - interval '250 milliseconds'
                         THEN statement_timestamp() ELSE m.next_delivery_at END + interval '2500 milliseconds'
                FROM due WHERE m.id=due.id RETURNING m.last_seq
                """, (row, index) -> row.getLong(1));
        if (claim.isEmpty()) return null;
        return new CommittedDelivery("demo", recordBall("demo", claim.getFirst(), UUID.randomUUID(),
                frame -> DemoOutcomes.draw(frame, random)));
    }

    private Ball recordBall(String id, long last, UUID eventId, Function<Score.Frame, Outcome> choose) {
        int cycle = latest(id);
        int overs = db.queryForObject("SELECT overs FROM matches WHERE id=?", Integer.class, id);
        var teams = teams(id, cycle);
        var balls = history(id, cycle);
        Score score = replay(teams, overs, balls);
        if (score.current().complete()) {
            nextCycle(id, ++cycle);
            score = new Score(teams, overs);
        }
        var before = score.current();
        Outcome outcome = choose.apply(before);
        var after = score.play(outcome);
        long seq = Math.incrementExact(last);
        db.update("""
                INSERT INTO deliveries(match_id,seq,event_id,cycle,innings_no,striker,partner,bowler,
                                       bat,extra,additional,dismissal)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
                """, id, seq, eventId, cycle, before.innings(), before.striker(), before.nonStriker(),
                before.bowler(), outcome.bat(), outcome.extra().name(), outcome.additional(),
                outcome.dismissal() == null ? null : outcome.dismissal().name());
        db.update("UPDATE matches SET last_seq=? WHERE id=?", seq, id);
        if (after.complete() || (outcome.legal() && after.legalBalls() % 6 == 0)) {
            int over = before.legalBalls() / 6 + 1;
            int runs = outcome.total();
            int legal = 0;
            for (var prior : balls) {
                if (prior.cycle() != cycle || prior.innings() != before.innings()) continue;
                if (legal / 6 + 1 == over) runs += prior.runs();
                if (prior.legal()) legal++;
            }
            events.publishEvent(new OverEnded(id, cycle, before.innings(), over, runs));
        }
        return new Ball(seq, cycle, before.innings(), before.striker(), before.nonStriker(),
                before.bowler(), outcome, outcome.total(), outcome.legal());
    }
}
