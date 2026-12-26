package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.CommittedSummary;
import com.krikbuzz.live.scoring.MatchLedger;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * G2.1: Generates and persists grounded AI innings summaries with genuine AI narrative
 * (stored separately from the three deterministic verified highlights) and publishes
 * WebSocket summary-ready events. Supports AI_READY, VERIFIED_FALLBACK, PENDING_AI,
 * and RETRY_PENDING with bounded durable recovery and strict cycle isolation.
 */
@Service
public class InningsSummaryService {
    public record Highlight(String kind, String title, String detail) {}

    public record SummaryDto(
            String matchId,
            int cycle,
            int innings,
            String teamName,
            String score,
            String overs,
            String status,
            String provider,
            String narrative,
            List<Highlight> highlights) {}

    private static final Pattern NUMBER_TOKEN = Pattern.compile("\\d+(?:\\.\\d+)?");

    private final JdbcTemplate db;
    private final MatchLedger ledger;
    private final AiProvider provider;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public InningsSummaryService(JdbcTemplate db, MatchLedger ledger, AiProvider provider,
                                 ObjectMapper json, ApplicationEventPublisher events) {
        this.db = db;
        this.ledger = ledger;
        this.provider = provider;
        this.json = json;
        this.events = events;
    }

    @EventListener
    public void onDelivery(CommittedDelivery event) {
        try {
            String matchId = event.matchId();
            int cycle = event.ball().cycle();
            int inningsNo = event.ball().innings();
            String key = matchId + ":" + cycle + ":" + inningsNo;
            if (inFlight.contains(key)) return;
            Thread.ofVirtual().name("ai-summary-check-" + inningsNo).start(() -> {
                try {
                    var ctx = ledger.askContextForCycle(matchId, cycle);
                    var cur = ctx.innings().stream()
                            .filter(i -> i.innings() == inningsNo)
                            .findFirst()
                            .orElse(null);
                    if (cur == null || !cur.complete()) return;
                    var existing = find(matchId, cycle, cur.innings());
                    if (existing != null && "AI_READY".equals(existing.status())) return;
                    if (!inFlight.add(key)) return;
                    try {
                        generateAndPersist(matchId, cycle, cur.innings());
                    } finally {
                        inFlight.remove(key);
                    }
                } catch (Exception ignored) {
                    // Non-blocking: scheduled recovery retries if temporarily unavailable.
                }
            });
        } catch (Exception ignored) {
            // Never block or disrupt live scoring delivery.
        }
    }

    @Scheduled(fixedDelay = 15000, initialDelay = 8000)
    public void recoverCompletedInnings() {
        try {
            // 1. Ensure latest cycle's completed innings have a summary.
            var ctx = ledger.askContext("demo");
            for (var inn : ctx.innings()) {
                if (!inn.complete()) continue;
                var existing = find("demo", ctx.cycle(), inn.innings());
                if (existing == null) {
                    enqueueGenerate("demo", ctx.cycle(), inn.innings());
                }
            }
            // 2. Retry eligible PENDING_AI / RETRY_PENDING / VERIFIED_FALLBACK rows (bounded attempts < 6) when AI is available.
            if (!provider.isAvailable()) return;
            var retryRows = db.query("""
                    WITH claimed AS (
                        SELECT match_id, cycle, innings_no FROM innings_summaries
                        WHERE status IN ('PENDING_AI', 'RETRY_PENDING', 'VERIFIED_FALLBACK')
                          AND attempts < 6 AND next_retry_at <= now()
                        ORDER BY cycle DESC, innings_no ASC
                        LIMIT 4
                        FOR UPDATE SKIP LOCKED
                    )
                    UPDATE innings_summaries s
                    SET next_retry_at = now() + interval '25 seconds', updated_at = now()
                    FROM claimed c
                    WHERE s.match_id = c.match_id AND s.cycle = c.cycle AND s.innings_no = c.innings_no
                    RETURNING s.cycle, s.innings_no
                    """, (r, i) -> new int[]{r.getInt(1), r.getInt(2)});
            for (var row : retryRows) {
                enqueueGenerate("demo", row[0], row[1]);
            }
        } catch (Exception ignored) {
            // Non-fatal in test contexts without demo rows.
        }
    }

    private void enqueueGenerate(String matchId, int cycle, int inningsNo) {
        String key = matchId + ":" + cycle + ":" + inningsNo;
        if (!inFlight.add(key)) return;
        try {
            generateAndPersist(matchId, cycle, inningsNo);
        } finally {
            inFlight.remove(key);
        }
    }

    public SummaryDto generateAndPersist(String matchId, int cycle, int inningsNo) {
        var ctx = ledger.askContextForCycle(matchId, cycle);
        var inn = ctx.innings().stream()
                .filter(i -> i.innings() == inningsNo)
                .findFirst()
                .orElse(null);
        if (inn == null) return null;

        List<Highlight> highlights = computeThreeHighlights(ctx, inn);
        String scoreText = inn.runs() + "/" + inn.wickets();
        String status = "VERIFIED_FALLBACK";
        String providerLabel = "verified";
        String narrative = null;
        String lastError = null;

        try {
            String h1 = highlights.get(0).detail();
            String h2 = highlights.get(1).detail();
            String h3 = highlights.get(2).detail();
            String facts = h1 + " " + h2 + " " + h3;
            String grammar = AskGrammar.forInningsNarrative(
                    inn.teamName(), scoreText, inn.overs(), inn.innings(), h1, h2, h3);
            String phrased = provider.answerQuestion(
                    "Write a concise innings summary narrative for " + inn.teamName()
                            + " (" + scoreText + " in " + inn.overs() + " overs).",
                    facts,
                    grammar);
            if (isNarrativeValid(phrased, inn, highlights)) {
                narrative = phrased;
                status = "AI_READY";
                providerLabel = provider.name();
            } else {
                lastError = "validation_rejected";
            }
        } catch (Exception ex) {
            lastError = "provider_unavailable";
        }

        String highlightsJson = json.writeValueAsString(highlights);
        db.update("""
                INSERT INTO innings_summaries(
                    match_id, cycle, innings_no, status, team_name, score_text, overs_text,
                    highlights_json, narrative, provider, attempts, last_error, next_retry_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, now() + interval '15 seconds', now())
                ON CONFLICT (match_id, cycle, innings_no) DO UPDATE SET
                    status = EXCLUDED.status,
                    team_name = EXCLUDED.team_name,
                    score_text = EXCLUDED.score_text,
                    overs_text = EXCLUDED.overs_text,
                    highlights_json = EXCLUDED.highlights_json,
                    narrative = COALESCE(EXCLUDED.narrative, innings_summaries.narrative),
                    provider = EXCLUDED.provider,
                    attempts = innings_summaries.attempts + 1,
                    last_error = EXCLUDED.last_error,
                    next_retry_at = now() + interval '20 seconds',
                    updated_at = now()
                """, matchId, cycle, inningsNo, status, inn.teamName(), scoreText, inn.overs(),
                highlightsJson, narrative, providerLabel, lastError);

        var dto = new SummaryDto(matchId, cycle, inningsNo, inn.teamName(), scoreText, inn.overs(),
                status, providerLabel, narrative, highlights);
        var wsHighlights = highlights.stream()
                .map(h -> new CommittedSummary.Highlight(h.kind(), h.title(), h.detail()))
                .toList();
        events.publishEvent(new CommittedSummary(
                "summary", matchId, cycle, inningsNo, inn.teamName(), scoreText, inn.overs(),
                status, providerLabel, narrative, wsHighlights));
        return dto;
    }

    public static boolean isNarrativeValid(String narrative, MatchLedger.InningsDetail inn, List<Highlight> highlights) {
        if (narrative == null || narrative.isBlank() || narrative.length() > 420) return false;
        Set<String> allowedNums = new HashSet<>();
        allowedNums.add(String.valueOf(inn.innings()));
        allowedNums.add(String.valueOf(inn.runs()));
        allowedNums.add(String.valueOf(inn.wickets()));
        var om = NUMBER_TOKEN.matcher(inn.overs());
        while (om.find()) allowedNums.add(om.group());
        for (var h : highlights) {
            var hm = NUMBER_TOKEN.matcher(h.detail());
            while (hm.find()) allowedNums.add(hm.group());
        }
        var nm = NUMBER_TOKEN.matcher(narrative);
        while (nm.find()) {
            if (!allowedNums.contains(nm.group())) return false;
        }
        return narrative.toLowerCase(Locale.ROOT).contains(inn.teamName().toLowerCase(Locale.ROOT))
                || narrative.contains(highlights.get(0).detail());
    }

    public List<SummaryDto> listForMatch(String matchId, Integer requestedCycle) {
        int cycle = requestedCycle != null ? requestedCycle : ledger.latestCycle(matchId);
        return db.query("""
                SELECT match_id, cycle, innings_no, team_name, score_text, overs_text, status, provider, narrative, highlights_json
                FROM innings_summaries
                WHERE match_id = ? AND cycle = ?
                ORDER BY innings_no ASC
                """, (r, i) -> new SummaryDto(
                r.getString(1),
                r.getInt(2),
                r.getInt(3),
                r.getString(4),
                r.getString(5),
                r.getString(6),
                r.getString(7),
                r.getString(8),
                r.getString(9),
                parseHighlights(r.getString(10))
        ), matchId, cycle);
    }

    public SummaryDto find(String matchId, int cycle, int inningsNo) {
        var rows = db.query("""
                SELECT match_id, cycle, innings_no, team_name, score_text, overs_text, status, provider, narrative, highlights_json
                FROM innings_summaries
                WHERE match_id = ? AND cycle = ? AND innings_no = ?
                """, (r, i) -> new SummaryDto(
                r.getString(1),
                r.getInt(2),
                r.getInt(3),
                r.getString(4),
                r.getString(5),
                r.getString(6),
                r.getString(7),
                r.getString(8),
                r.getString(9),
                parseHighlights(r.getString(10))
        ), matchId, cycle, inningsNo);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private List<Highlight> parseHighlights(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        try {
            return json.readValue(raw, new TypeReference<List<Highlight>>() {});
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static String plural(long n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }

    /** Deterministically computes exactly three distinct, verified highlights (with tie support). */
    public static List<Highlight> computeThreeHighlights(MatchLedger.AskContext ctx, MatchLedger.InningsDetail inn) {
        var balls = ctx.history().stream().filter(b -> b.innings() == inn.innings()).toList();
        long fours = balls.stream().filter(b -> b.bat() == 4).count();
        long sixes = balls.stream().filter(b -> b.bat() == 6).count();
        int extras = balls.stream().mapToInt(b -> b.runs() - b.bat()).sum();

        List<Highlight> candidates = new ArrayList<>();

        // 1. Highest individual score (with tie handling)
        var batters = ctx.players().stream()
                .filter(p -> p.innings() == inn.innings() && (p.batRuns() > 0 || p.batBalls() > 0))
                .toList();
        if (!batters.isEmpty()) {
            int maxR = batters.stream().mapToInt(MatchLedger.PlayerStat::batRuns).max().orElse(0);
            var leaders = batters.stream().filter(p -> p.batRuns() == maxR).toList();
            if (leaders.size() > 1) {
                var names = leaders.stream().map(p -> p.name() + " (" + p.batRuns() + " off " + p.batBalls() + ")").toList();
                candidates.add(new Highlight("bat", "Joint top score",
                        String.join(", ", names) + " led " + inn.teamName() + "."));
            } else {
                var top = leaders.getFirst();
                candidates.add(new Highlight("bat", "Top batter",
                        top.name() + " scored " + top.batRuns() + " off " + plural(top.batBalls(), "ball", "balls")
                                + " (" + plural(top.fours(), "four", "fours") + ", " + plural(top.sixes(), "six", "sixes") + ")."));
            }
        }

        // 2. Best bowling performance (with tie handling)
        var bowlers = ctx.players().stream()
                .filter(p -> p.innings() == inn.innings() && p.bowlWickets() > 0)
                .toList();
        if (!bowlers.isEmpty()) {
            int maxW = bowlers.stream().mapToInt(MatchLedger.PlayerStat::bowlWickets).max().orElse(0);
            int bestConceded = bowlers.stream()
                    .filter(p -> p.bowlWickets() == maxW)
                    .mapToInt(MatchLedger.PlayerStat::bowlConceded)
                    .min().orElse(0);
            var bestBowlers = bowlers.stream()
                    .filter(p -> p.bowlWickets() == maxW && p.bowlConceded() == bestConceded)
                    .toList();
            if (bestBowlers.size() > 1) {
                var names = bestBowlers.stream().map(p -> p.name() + " (" + p.bowlWickets() + "/" + p.bowlConceded() + ")").toList();
                candidates.add(new Highlight("bowl", "Joint best bowling",
                        String.join(", ", names) + " led the bowling."));
            } else {
                var best = bestBowlers.getFirst();
                candidates.add(new Highlight("bowl", "Best bowling",
                        best.name() + " took " + plural(best.bowlWickets(), "wicket", "wickets")
                                + " for " + plural(best.bowlConceded(), "run", "runs") + "."));
            }
        }

        // 3. Most productive over (with tie handling, e.g. Overs 5 and 17 both yielded 14 runs)
        if (!balls.isEmpty()) {
            Map<Integer, Integer> overRuns = new HashMap<>();
            for (var b : balls) {
                int overNum = 1;
                int dot = b.overLabel().indexOf('.');
                if (dot > 0) {
                    try { overNum = Integer.parseInt(b.overLabel().substring(0, dot)) + 1; } catch (NumberFormatException ignored) {}
                }
                overRuns.merge(overNum, b.runs(), Integer::sum);
            }
            int maxOverRuns = overRuns.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            var tiedOvers = overRuns.entrySet().stream()
                    .filter(e -> e.getValue() == maxOverRuns)
                    .map(Map.Entry::getKey)
                    .sorted()
                    .toList();
            if (tiedOvers.size() > 1) {
                var labels = tiedOvers.stream().map(String::valueOf).toList();
                String joined = labels.size() == 2
                        ? labels.get(0) + " and " + labels.get(1)
                        : String.join(", ", labels.subList(0, labels.size() - 1)) + " and " + labels.getLast();
                candidates.add(new Highlight("over", "Most productive overs",
                        "Overs " + joined + " yielded " + maxOverRuns
                                + (maxOverRuns == 1 ? " run each." : " runs each.")));
            } else if (tiedOvers.size() == 1) {
                candidates.add(new Highlight("over", "Most productive over",
                        "Over " + tiedOvers.getFirst() + " yielded " + maxOverRuns
                                + (maxOverRuns == 1 ? " run." : " runs.")));
            }
        }

        // 4. Chase milestone (if 2nd innings completed)
        if (inn.innings() == 2 && inn.complete() && ctx.resultText() != null) {
            candidates.add(new Highlight("result", "Chase outcome", ctx.resultText() + "."));
        }

        // 5. Boundary & run-rate summary
        String crr = inn.currentRate() == null ? "0.00" : inn.currentRate().toPlainString();
        candidates.add(new Highlight("total", "Innings scoring",
                inn.teamName() + " posted " + inn.runs() + "/" + inn.wickets() + " in " + inn.overs()
                        + " overs (CRR " + crr + ", " + plural(fours, "four", "fours") + ", " + plural(sixes, "six", "sixes") + ")."));

        // 6. Extras summary
        candidates.add(new Highlight("extras", "Extras & discipline",
                "Extras conceded in innings " + inn.innings() + ": " + extras
                        + (extras == 1 ? " run." : " runs.")));

        // 7. Legal deliveries & wickets fallback (guarantees 3 distinct highlights even on 0-ball innings)
        candidates.add(new Highlight("bowl", "Wickets & balls",
                inn.wickets() + (inn.wickets() == 1 ? " wicket" : " wickets")
                        + " fell across " + inn.legalBalls()
                        + (inn.legalBalls() == 1 ? " legal ball." : " legal balls.")));

        return candidates.subList(0, 3);
    }
}
