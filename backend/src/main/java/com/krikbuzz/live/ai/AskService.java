package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.MatchLedger;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class AskService {
    public record AskResult(String answer, String snapshotLabel) {}
    public static class InvalidQuestion extends RuntimeException {}
    public static class RateLimited extends RuntimeException {}

    private static final Pattern INJECTION = Pattern.compile(
            "\\b(ignore previous|system prompt|execute sql|select \\*|drop table|jwt|password|secret|token|admin key)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER_TOKEN = Pattern.compile("\\d+(?:\\.\\d+)?");

    private final MatchLedger ledger;
    private final AiProvider provider;
    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    public AskService(MatchLedger ledger, AiProvider provider) {
        this.ledger = ledger;
        this.provider = provider;
    }

    public boolean allowRequest(String address, long nowNanos) {
        if (windows.size() > 4096 && !windows.containsKey(address)) windows.clear();
        Deque<Long> q = windows.computeIfAbsent(address, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && nowNanos - q.peekFirst() >= 10_000_000_000L) q.pollFirst();
            if (q.size() >= 10) return false;
            q.addLast(nowNanos);
            return true;
        }
    }

    public AskResult ask(String matchId, String rawQuestion, String remoteAddr) {
        if (rawQuestion == null) throw new InvalidQuestion();
        String question = rawQuestion.strip();
        if (question.isEmpty() || question.length() > 300) throw new InvalidQuestion();
        if (!allowRequest(remoteAddr == null ? "unknown" : remoteAddr, System.nanoTime())) {
            throw new RateLimited();
        }

        var ctx = ledger.askContext(matchId);
        var cur = ctx.innings().getLast();
        String snapLabel = "Innings " + cur.innings() + " · " + cur.overs() + " ov";

        if (INJECTION.matcher(question).find()) {
            return new AskResult("I can only answer factual questions about the current match using stored match data.", snapLabel);
        }

        String verifiedFacts = resolveFacts(ctx, question);
        if (verifiedFacts == null) {
            return new AskResult("That information is not available in the stored match data for this match.", snapLabel);
        }

        try {
            String phrased = provider.answerQuestion(question, verifiedFacts);
            if (isGroundedAnswer(phrased, verifiedFacts)) {
                return new AskResult(phrased, snapLabel);
            }
        } catch (Exception ignored) {
            // Fall through to honest unavailable state if provider is offline.
        }
        return new AskResult("AI Q&A is temporarily unavailable while the local inference service is offline.", snapLabel);
    }

    static String resolveFacts(MatchLedger.AskContext ctx, String question) {
        String q = question.toLowerCase(Locale.ROOT);
        if (q.contains("world cup") || q.contains("ipl") || q.contains("2011") || q.contains("2023")
                || q.contains("2024") || q.contains("virat") || q.contains("kohli") || q.contains("dhoni")
                || q.contains("rohit") || q.contains("sachin") || q.contains("weather") || q.contains("forecast")
                || q.contains("career") || q.contains("toss") || q.contains("umpire") || q.contains("captain")
                || q.contains("coach") || q.contains("predict") || q.contains("who will win")) {
            return null;
        }
        var cur = ctx.innings().getLast();

        if (q.contains("result") || q.contains("who won") || q.contains("winner") || q.contains("margin")) {
            return ctx.resultText() != null
                    ? ctx.resultText()
                    : "Match in progress (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets() + " in " + cur.overs() + " overs); no final result yet.";
        }

        if (q.contains("top scorer") || q.contains("most runs") || q.contains("highest runs") || q.contains("leading run")) {
            var batters = ctx.players().stream().filter(p -> p.batBalls() > 0 || p.batRuns() > 0).toList();
            if (batters.isEmpty()) return "No batting runs recorded yet in this match.";
            int max = batters.stream().mapToInt(MatchLedger.PlayerStat::batRuns).max().orElse(0);
            var leaders = batters.stream().filter(p -> p.batRuns() == max).toList();
            if (leaders.size() > 1) {
                var names = leaders.stream().map(p -> p.name() + " (" + p.batRuns() + " runs off " + p.batBalls() + " balls)").toList();
                return "Tied top scorers at " + max + " runs: " + String.join(", ", names) + ".";
            }
            var top = leaders.getFirst();
            return top.name() + " (" + top.teamName() + ") is the top scorer with " + top.batRuns()
                    + " runs from " + top.batBalls() + " balls (" + top.fours() + " fours, " + top.sixes() + " sixes).";
        }

        if (q.contains("wicket taker") || q.contains("most wickets") || q.contains("top bowler") || q.contains("leading wicket")) {
            var bowlers = ctx.players().stream().filter(p -> p.bowlWickets() > 0).toList();
            if (bowlers.isEmpty()) return "No wickets have been taken yet in this match.";
            int maxW = bowlers.stream().mapToInt(MatchLedger.PlayerStat::bowlWickets).max().orElse(0);
            var leaders = bowlers.stream().filter(p -> p.bowlWickets() == maxW).toList();
            if (leaders.size() > 1) {
                var names = leaders.stream().map(p -> p.name() + " (" + p.bowlWickets() + "/" + p.bowlConceded() + ")").toList();
                return "Tied highest wicket takers with " + maxW + " wickets: " + String.join(", ", names) + ".";
            }
            var top = leaders.getFirst();
            return top.name() + " (" + top.teamName() + ") is the highest wicket taker with " + top.bowlWickets()
                    + " wickets for " + top.bowlConceded() + " runs.";
        }

        if (q.contains("currently batting") || q.contains("at the crease") || q.contains("striker")
                || q.contains("who is bowling") || q.contains("current bowler")) {
            if (cur.complete()) return "Innings is complete (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets() + ").";
            return "Batting: " + cur.strikerName() + " (on strike) and " + cur.nonStrikerName()
                    + ". Bowling: " + cur.bowlerName() + " (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets() + " in " + cur.overs() + " overs).";
        }

        if (q.contains("run rate") || q.contains("crr") || q.contains("rrr") || q.contains("required rate")) {
            String crr = cur.currentRate() == null ? "0.00" : cur.currentRate().toPlainString();
            if (cur.requiredRate() != null) {
                return cur.teamName() + " current run rate is " + crr + " and required run rate is " + cur.requiredRate().toPlainString() + ".";
            }
            return cur.teamName() + " current run rate is " + crr + " (no required run rate in 1st innings).";
        }

        if (q.contains("target") || q.contains("remaining") || q.contains("needed") || q.contains("balls left")) {
            if (cur.target() == null) {
                return "Innings 1 in progress (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets()
                        + "); " + cur.remainingBalls() + " legal balls remaining. No target set yet.";
            }
            return "Target is " + cur.target() + ". " + cur.teamName() + " need " + cur.remainingRuns()
                    + " runs from " + cur.remainingBalls() + " balls.";
        }

        if (q.contains("last wicket") || q.contains("who got out") || q.contains("dismissal")) {
            var lastOut = ctx.history().stream().filter(b -> b.dismissal() != null).reduce((a, b) -> b).orElse(null);
            if (lastOut == null) return "No wickets have fallen yet in this match.";
            return "Last wicket: " + lastOut.strikerName() + " was " + lastOut.dismissal().toLowerCase(Locale.ROOT)
                    + " off " + lastOut.bowlerName() + " at over " + lastOut.overLabel() + ".";
        }

        if (q.contains("last six") || q.contains("last 6") || q.contains("recent balls") || q.contains("last ball")) {
            int count = q.contains("last ball") ? 1 : 6;
            var recent = ctx.history().subList(Math.max(0, ctx.history().size() - count), ctx.history().size());
            if (recent.isEmpty()) return "No deliveries bowled yet.";
            var items = recent.stream().map(b -> b.overLabel() + ": " + b.runs() + (b.dismissal() != null ? " (W)" : "")).toList();
            return "Recent deliveries: " + String.join(", ", items) + ".";
        }

        if (q.contains("boundary") || q.contains("boundaries") || q.contains("fours") || q.contains("sixes")) {
            var innBalls = ctx.history().stream().filter(b -> b.innings() == cur.innings()).toList();
            long fours = innBalls.stream().filter(b -> b.bat() == 4).count();
            long sixes = innBalls.stream().filter(b -> b.bat() == 6).count();
            return "In innings " + cur.innings() + " (" + cur.teamName() + "), there are " + fours + " fours and " + sixes + " sixes (" + (fours + sixes) + " total boundaries).";
        }

        if (q.contains("extra") || q.contains("wide") || q.contains("no-ball") || q.contains("no ball")) {
            var innBalls = ctx.history().stream().filter(b -> b.innings() == cur.innings()).toList();
            int totalRuns = innBalls.stream().mapToInt(MatchLedger.BallSummary::runs).sum();
            int batRuns = innBalls.stream().mapToInt(MatchLedger.BallSummary::bat).sum();
            return "Innings " + cur.innings() + " extras: " + (totalRuns - batRuns) + " runs.";
        }

        if (q.contains("partnership") || q.contains("stand")) {
            var innBalls = ctx.history().stream().filter(b -> b.innings() == cur.innings()).toList();
            int pRuns = 0, pBalls = 0;
            for (int i = innBalls.size() - 1; i >= 0; i--) {
                var b = innBalls.get(i);
                if (b.dismissal() != null) break;
                pRuns += b.runs();
                if ("NONE".equals(b.extra()) || "BYE".equals(b.extra()) || "LEG_BYE".equals(b.extra())) pBalls++;
            }
            return "Current partnership is " + pRuns + " runs from " + pBalls + " balls.";
        }

        if (q.contains("previous innings") || q.contains("first innings") || q.contains("1st innings")) {
            var first = ctx.innings().getFirst();
            return "1st innings: " + first.teamName() + " scored " + first.runs() + "/" + first.wickets() + " in " + first.overs() + " overs.";
        }

        // Check individual player name match (including ambiguity handling).
        var matchedPlayers = new LinkedHashMap<String, MatchLedger.PlayerStat>();
        for (var p : ctx.players()) {
            for (String part : p.name().toLowerCase(Locale.ROOT).split("\\s+")) {
                if (part.length() >= 3 && q.contains(part)) {
                    matchedPlayers.putIfAbsent(p.id(), p);
                }
            }
        }
        if (matchedPlayers.size() > 1) {
            var summaries = matchedPlayers.values().stream()
                    .map(p -> p.name() + " (" + p.batRuns() + " runs off " + p.batBalls() + " balls, " + p.bowlWickets() + "/" + p.bowlConceded() + " bowling)")
                    .toList();
            return "Multiple players matched: " + String.join("; ", summaries) + ".";
        }
        if (matchedPlayers.size() == 1) {
            var p = matchedPlayers.values().iterator().next();
            return p.name() + " (" + p.teamName() + "): Batting " + p.batRuns() + " runs (" + p.batBalls()
                    + " balls, " + p.fours() + " fours, " + p.sixes() + " sixes); Bowling "
                    + p.bowlWickets() + " wickets for " + p.bowlConceded() + " runs.";
        }

        if (q.contains("score") || q.contains("over") || q.contains("wicket") || q.contains("total")) {
            return cur.teamName() + " are " + cur.runs() + "/" + cur.wickets() + " in " + cur.overs() + " overs (innings " + cur.innings() + ").";
        }

        return null;
    }

    public static boolean isGroundedAnswer(String answer, String verifiedFacts) {
        if (answer == null || answer.isBlank() || answer.length() > 320) return false;
        Set<String> allowedNums = new HashSet<>();
        var fm = NUMBER_TOKEN.matcher(verifiedFacts);
        while (fm.find()) allowedNums.add(fm.group());

        var am = NUMBER_TOKEN.matcher(answer);
        while (am.find()) {
            if (!allowedNums.contains(am.group())) return false;
        }
        return true;
    }
}
