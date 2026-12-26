package com.krikbuzz.live.ai;

import com.krikbuzz.live.realtime.DistributedRateLimiter;
import com.krikbuzz.live.scoring.MatchLedger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

@Service
public class AskService {
    public enum MatchScope { CURRENT_MATCH, UNSUPPORTED }
    public enum InningsScope { CURRENT, FIRST, SECOND, MATCH_TOTAL }
    public enum Intent {
        INJECTION, UNSUPPORTED, PLAYER_STAT, PLAYER_AMBIGUOUS,
        TOP_SCORER, TOP_BOWLER, CURRENT_PLAYERS, RUN_RATE, TARGET_REMAINING,
        LAST_WICKET, LAST_SIX, TEAM_BOUNDARIES, WIDES, NO_BALLS, BYES, LEG_BYES,
        EXTRAS, PARTNERSHIP, PREVIOUS_INNINGS, RESULT, SCORE
    }
    public enum RequestedStat { ALL, RUNS, BALLS, FOURS, SIXES, STRIKE_RATE, WICKETS, CONCEDED, ECONOMY }

    public record QuestionPlan(
            MatchScope matchScope,
            InningsScope inningsScope,
            Intent intent,
            RequestedStat stat,
            List<String> matchedPlayerIds,
            String matchedTeamName) {}

    public record ResolvedFact(
            String coreFact,
            String snapshotLabel,
            Set<String> requiredTokens,
            boolean expectsPositiveCount,
            boolean expectsZeroCount) {}

    public record AskResult(String answer, String snapshotLabel) {}
    public static class InvalidQuestion extends RuntimeException {}
    public static class RateLimited extends RuntimeException {}

    private static final Pattern INJECTION = Pattern.compile(
            "\\b(ignore previous|system prompt|execute sql|select \\*|drop table|jwt|password|secret|token|admin key|api key)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern UNSUPPORTED_SCOPE = Pattern.compile(
            "\\b(yesterday|yesterdays|yesterday's|last match|last game|last week|last month|last year|"
                    + "tomorrow|next match|next game|previous match|previous game|other match|earlier match|"
                    + "world cup|ipl|odi|test match|t10|ashes|champions trophy|asia cup|bbl|"
                    + "mumbai indians|chennai super kings|csk|rcb|kkr|srh|royal challengers|knight riders|"
                    + "sunrisers|rajasthan royals|delhi capitals|punjab kings|lucknow super giants|gujarat titans|"
                    + "india|australia|england|pakistan|south africa|new zealand|sri lanka|bangladesh|afghanistan|"
                    + "virat|kohli|dhoni|rohit|sachin|bumrah|tendulkar|root|smith|stokes|cummins|babar|"
                    + "weather|forecast|rain|humidity|temperature|pitch report|career|all-time|all time|"
                    + "toss|umpire|referee|captain|coach|owner|sponsor|ticket|stadium capacity|"
                    + "predict|prediction|probability|who will win|odds|bet|betting|wager|"
                    + "salary|age|birthday|height|wife|net worth|injury|ranking|rankings|head to head)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER_TOKEN = Pattern.compile("\\d+(?:\\.\\d+)?");

    private final MatchLedger ledger;
    private final AiProvider provider;
    private final DistributedRateLimiter distributedRateLimiter;
    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    public AskService(MatchLedger ledger, AiProvider provider) {
        this(ledger, provider, null);
    }

    @Autowired
    public AskService(MatchLedger ledger, AiProvider provider,
                      @Nullable DistributedRateLimiter distributedRateLimiter) {
        this.ledger = ledger;
        this.provider = provider;
        this.distributedRateLimiter = distributedRateLimiter;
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
        String addr = remoteAddr == null ? "unknown" : remoteAddr;
        Boolean dist = distributedRateLimiter == null ? null : distributedRateLimiter.tryAcquire("ask", addr, 10, 10);
        if (dist != null ? !dist : !allowRequest(addr, System.nanoTime())) {
            throw new RateLimited();
        }

        var ctx = ledger.askContext(matchId);
        var cur = ctx.innings().getLast();
        String snapLabel = "Innings " + cur.innings() + " · " + cur.overs() + " ov";

        QuestionPlan plan = planQuestion(ctx, question);
        if (plan.intent() == Intent.INJECTION) {
            return new AskResult("I can only answer factual questions about the current match using stored match data.", snapLabel);
        }
        if (plan.matchScope() == MatchScope.UNSUPPORTED || plan.intent() == Intent.UNSUPPORTED) {
            return new AskResult("That information is not available in the stored match data for this match.", snapLabel);
        }

        ResolvedFact fact = computeFact(ctx, plan, question);
        if (fact == null) {
            return new AskResult("That information is not available in the stored match data for this match.", snapLabel);
        }

        try {
            String grammar = AskGrammar.forFact(fact.coreFact());
            String phrased = provider.answerQuestion(question, fact.coreFact(), grammar);
            if (isSemanticallyValid(phrased, fact)) {
                return new AskResult(phrased, fact.snapshotLabel());
            }
        } catch (Exception ignored) {
            // Honest fallback below — never misrepresent deterministic output as LLM output.
        }
        return new AskResult("[Verified match data] " + fact.coreFact(), fact.snapshotLabel());
    }

    public static QuestionPlan planQuestion(MatchLedger.AskContext ctx, String rawQuestion) {
        String q = rawQuestion.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (INJECTION.matcher(q).find()) {
            return new QuestionPlan(MatchScope.UNSUPPORTED, InningsScope.CURRENT, Intent.INJECTION, RequestedStat.ALL, List.of(), null);
        }
        if (UNSUPPORTED_SCOPE.matcher(q).find()) {
            return new QuestionPlan(MatchScope.UNSUPPORTED, InningsScope.CURRENT, Intent.UNSUPPORTED, RequestedStat.ALL, List.of(), null);
        }

        InningsScope innScope = InningsScope.CURRENT;
        if (q.contains("first innings") || q.contains("1st innings") || q.contains("previous innings")) {
            innScope = InningsScope.FIRST;
        } else if (q.contains("second innings") || q.contains("2nd innings")) {
            innScope = InningsScope.SECOND;
        } else if (q.contains("whole match") || q.contains("entire match") || q.contains("both innings")
                || q.contains("overall") || q.contains("in the match") || q.contains("have there been")
                || q.contains("this match")) {
            innScope = InningsScope.MATCH_TOTAL;
        }

        // Resolve requested stat.
        RequestedStat stat = RequestedStat.ALL;
        if (q.contains("six") || q.contains("6s")) stat = RequestedStat.SIXES;
        else if (q.contains("four") || q.contains("4s")) stat = RequestedStat.FOURS;
        else if (q.contains("strike rate") || q.contains("sr")) stat = RequestedStat.STRIKE_RATE;
        else if (q.contains("economy") || q.contains("eco")) stat = RequestedStat.ECONOMY;
        else if (q.contains("wicket") || q.contains("concede")) stat = q.contains("concede") ? RequestedStat.CONCEDED : RequestedStat.WICKETS;
        else if (q.contains("ball") && !q.contains("no ball") && !q.contains("no-ball")) stat = RequestedStat.BALLS;
        else if (q.contains("run")) stat = RequestedStat.RUNS;

        String matchedTeam = null;
        var allTeams = new LinkedHashSet<String>();
        for (var inn : ctx.innings()) {
            if (inn.teamName() != null && !inn.teamName().isBlank()) allTeams.add(inn.teamName());
        }
        for (var p : ctx.players()) {
            if (p.teamName() != null && !p.teamName().isBlank()) allTeams.add(p.teamName());
        }
        var seenTeams = new LinkedHashSet<String>();
        for (String tn : allTeams) {
            if (q.contains(tn.toLowerCase(Locale.ROOT))) {
                seenTeams.add(tn);
            }
        }
        if (seenTeams.size() == 1) {
            matchedTeam = seenTeams.iterator().next();
        } else if (seenTeams.isEmpty()) {
            for (String tn : allTeams) {
                for (String token : tn.toLowerCase(Locale.ROOT).split("\\s+")) {
                    if (token.length() >= 4 && Pattern.compile("\\b" + Pattern.quote(token) + "\\b").matcher(q).find()) {
                        seenTeams.add(tn);
                        break;
                    }
                }
            }
            if (seenTeams.size() == 1) {
                matchedTeam = seenTeams.iterator().next();
            }
        }

        // Resolve named players BEFORE aggregate team statistics!
        List<String> fullMatches = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();
        for (var p : ctx.players()) {
            if (q.contains(p.name().toLowerCase(Locale.ROOT)) && seenIds.add(p.id())) {
                fullMatches.add(p.id());
            }
        }
        if (fullMatches.size() == 1) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.PLAYER_STAT, stat, fullMatches, matchedTeam);
        }
        if (fullMatches.size() > 1) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.PLAYER_AMBIGUOUS, stat, fullMatches, matchedTeam);
        }

        // Token match only if no full name matched.
        Set<String> tokenIds = new LinkedHashSet<>();
        for (var p : ctx.players()) {
            for (String part : p.name().toLowerCase(Locale.ROOT).split("\\s+")) {
                if (part.length() >= 3 && Pattern.compile("\\b" + Pattern.quote(part) + "\\b").matcher(q).find()) {
                    tokenIds.add(p.id());
                }
            }
        }
        if (tokenIds.size() == 1) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.PLAYER_STAT, stat, List.copyOf(tokenIds), matchedTeam);
        }
        if (tokenIds.size() > 1) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.PLAYER_AMBIGUOUS, stat, List.copyOf(tokenIds), matchedTeam);
        }

        // Specific extras before generic score/runs.
        if (q.contains("wide")) return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.WIDES, stat, List.of(), matchedTeam);
        if (q.contains("no-ball") || q.contains("no ball") || q.contains("noball")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.NO_BALLS, stat, List.of(), matchedTeam);
        }
        if (q.contains("leg-bye") || q.contains("leg bye") || q.contains("legbye")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.LEG_BYES, stat, List.of(), matchedTeam);
        }
        if (q.contains("bye")) return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.BYES, stat, List.of(), matchedTeam);
        if (q.contains("extra")) return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.EXTRAS, stat, List.of(), matchedTeam);

        // Aggregate intents.
        if (q.contains("result") || q.contains("who won") || q.contains("winner") || q.contains("margin")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.RESULT, stat, List.of(), matchedTeam);
        }
        if (q.contains("top scorer") || q.contains("most runs") || q.contains("highest runs")
                || q.contains("leading run") || q.contains("highest scorer")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.TOP_SCORER, stat, List.of(), matchedTeam);
        }
        if (q.contains("wicket taker") || q.contains("most wickets") || q.contains("top bowler")
                || q.contains("leading wicket") || q.contains("highest wicket")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.TOP_BOWLER, stat, List.of(), matchedTeam);
        }
        if (q.contains("currently batting") || q.contains("at the crease") || q.contains("striker")
                || q.contains("non-striker") || q.contains("who is bowling") || q.contains("current bowler")
                || q.contains("on strike")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.CURRENT_PLAYERS, stat, List.of(), matchedTeam);
        }
        if (q.contains("run rate") || q.contains("crr") || q.contains("rrr") || q.contains("required rate")
                || q.contains("current rate")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.RUN_RATE, stat, List.of(), matchedTeam);
        }
        if (q.contains("target") || q.contains("remaining") || q.contains("needed") || q.contains("balls left")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.TARGET_REMAINING, stat, List.of(), matchedTeam);
        }
        if (q.contains("last wicket") || q.contains("who got out") || q.contains("last dismissal") || q.contains("dismissal")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.LAST_WICKET, stat, List.of(), matchedTeam);
        }
        if (q.contains("last six") || q.contains("last 6") || q.contains("recent balls")
                || q.contains("recent deliveries") || q.contains("last ball") || q.contains("previous ball")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.LAST_SIX, stat, List.of(), matchedTeam);
        }
        if (q.contains("boundary") || q.contains("boundaries") || q.contains("four") || q.contains("six")
                || q.contains("4s") || q.contains("6s")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.TEAM_BOUNDARIES, stat, List.of(), matchedTeam);
        }
        if (q.contains("partnership") || q.contains("stand")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.PARTNERSHIP, stat, List.of(), matchedTeam);
        }
        if (innScope == InningsScope.FIRST && (q.contains("score") || q.contains("summary") || q.contains("happened") || q.contains("innings"))) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, InningsScope.FIRST, Intent.PREVIOUS_INNINGS, stat, List.of(), matchedTeam);
        }
        if (q.contains("score") || q.contains("over") || q.contains("wicket") || q.contains("total")) {
            return new QuestionPlan(MatchScope.CURRENT_MATCH, innScope, Intent.SCORE, stat, List.of(), matchedTeam);
        }
        return new QuestionPlan(MatchScope.UNSUPPORTED, innScope, Intent.UNSUPPORTED, stat, List.of(), matchedTeam);
    }

    public static ResolvedFact computeFact(MatchLedger.AskContext ctx, QuestionPlan plan, String rawQuestion) {
        var cur = ctx.innings().getLast();
        String snap = "Innings " + cur.innings() + " · " + cur.overs() + " ov";
        String q = rawQuestion.toLowerCase(Locale.ROOT);

        var teamInningsNums = plan.matchedTeamName() == null ? Set.<Integer>of()
                : ctx.innings().stream()
                        .filter(i -> i.teamName().equalsIgnoreCase(plan.matchedTeamName()))
                        .map(MatchLedger.InningsDetail::innings)
                        .collect(java.util.stream.Collectors.toSet());
        var teamInnings = plan.matchedTeamName() == null ? null
                : ctx.innings().stream()
                        .filter(i -> i.teamName().equalsIgnoreCase(plan.matchedTeamName()))
                        .findFirst()
                        .orElse(null);

        List<MatchLedger.BallSummary> scopedBalls = switch (plan.inningsScope()) {
            case FIRST -> ctx.history().stream().filter(b -> b.innings() == 1).toList();
            case SECOND -> ctx.history().stream().filter(b -> b.innings() == 2).toList();
            case MATCH_TOTAL -> ctx.history();
            case CURRENT -> ctx.history().stream().filter(b -> b.innings() == cur.innings()).toList();
        };
        if (plan.matchedTeamName() != null) {
            scopedBalls = scopedBalls.stream()
                    .filter(b -> teamInningsNums.contains(b.innings()))
                    .toList();
            if (scopedBalls.isEmpty() && plan.inningsScope() == InningsScope.CURRENT) {
                // When the named team batted in the other innings, scope to that team's batting innings.
                scopedBalls = ctx.history().stream()
                        .filter(b -> teamInningsNums.contains(b.innings()))
                        .toList();
            }
        }
        String scopeLabel = plan.matchedTeamName() != null
                ? "for " + plan.matchedTeamName()
                : switch (plan.inningsScope()) {
                    case FIRST -> "in innings 1";
                    case SECOND -> "in innings 2";
                    case MATCH_TOTAL -> "in this match";
                    case CURRENT -> "in innings " + cur.innings();
                };

        if (plan.inningsScope() == InningsScope.SECOND && ctx.innings().size() < 2) {
            return new ResolvedFact("Innings 2 has not started yet.", snap, Set.of("innings 2"), false, false);
        }

        // Never substitute the current batting team when a named team from the roster has not batted yet.
        if (plan.matchedTeamName() != null && teamInningsNums.isEmpty() && plan.intent() != Intent.TOP_BOWLER) {
            String tn = plan.matchedTeamName();
            String msg = switch (plan.intent()) {
                case TEAM_BOUNDARIES -> switch (plan.stat()) {
                    case SIXES -> tn + " have not batted yet in this match (0 sixes).";
                    case FOURS -> tn + " have not batted yet in this match (0 fours).";
                    default -> tn + " have not batted yet in this match (0 boundaries).";
                };
                case WIDES -> tn + " have not batted yet in this match (0 wides).";
                case NO_BALLS -> tn + " have not batted yet in this match (0 no-balls).";
                case BYES -> tn + " have not batted yet in this match (0 byes).";
                case LEG_BYES -> tn + " have not batted yet in this match (0 leg-byes).";
                case EXTRAS -> tn + " have not batted yet in this match (0 extras).";
                case TOP_SCORER -> "No batting runs have been recorded yet for " + tn + " (yet to bat).";
                default -> tn + " have not batted yet in this match.";
            };
            return new ResolvedFact(msg, snap, Set.of(tn.toLowerCase(Locale.ROOT)), false, true);
        }

        return switch (plan.intent()) {
            case PLAYER_AMBIGUOUS -> {
                var names = new LinkedHashSet<String>();
                for (String id : plan.matchedPlayerIds()) {
                    ctx.players().stream().filter(p -> p.id().equals(id)).findFirst().ifPresent(p -> names.add(p.name()));
                }
                yield new ResolvedFact(
                        "Multiple players matched: " + String.join(", ", names) + ". Please specify the full name.",
                        snap, names, false, false);
            }
            case PLAYER_STAT -> {
                String pid = plan.matchedPlayerIds().getFirst();
                var matching = ctx.players().stream().filter(p -> p.id().equals(pid)).toList();
                String name = matching.getFirst().name();
                int batRuns = matching.stream().mapToInt(MatchLedger.PlayerStat::batRuns).sum();
                int batBalls = matching.stream().mapToInt(MatchLedger.PlayerStat::batBalls).sum();
                int fours = matching.stream().mapToInt(MatchLedger.PlayerStat::fours).sum();
                int sixes = matching.stream().mapToInt(MatchLedger.PlayerStat::sixes).sum();
                int bowlWkts = matching.stream().mapToInt(MatchLedger.PlayerStat::bowlWickets).sum();
                int bowlConceded = matching.stream().mapToInt(MatchLedger.PlayerStat::bowlConceded).sum();
                int bowlBalls = matching.stream().mapToInt(MatchLedger.PlayerStat::bowlBalls).sum();

                String text = switch (plan.stat()) {
                    case SIXES -> name + " has hit " + sixes + (sixes == 1 ? " six" : " sixes") + " in this match.";
                    case FOURS -> name + " has hit " + fours + (fours == 1 ? " four" : " fours") + " in this match.";
                    case RUNS -> name + " has scored " + (batRuns == 1 ? "1 run" : batRuns + " runs") + " from " + (batBalls == 1 ? "1 ball" : batBalls + " balls") + " in this match.";
                    case BALLS -> name + " has faced " + batBalls + (batBalls == 1 ? " ball" : " balls") + " in this match.";
                    case STRIKE_RATE -> {
                        String sr = batBalls == 0 ? "0.00" : BigDecimal.valueOf(batRuns * 100.0 / batBalls).setScale(2, RoundingMode.HALF_UP).toPlainString();
                        yield name + " has a strike rate of " + sr + " (" + (batRuns == 1 ? "1 run" : batRuns + " runs") + " from " + (batBalls == 1 ? "1 ball" : batBalls + " balls") + ").";
                    }
                    case WICKETS -> name + " has taken " + bowlWkts + (bowlWkts == 1 ? " wicket" : " wickets") + " for " + (bowlConceded == 1 ? "1 run" : bowlConceded + " runs") + " in this match.";
                    case CONCEDED -> name + " has conceded " + bowlConceded + (bowlConceded == 1 ? " run" : " runs") + " in this match.";
                    case ECONOMY -> {
                        String eco = bowlBalls == 0 ? "0.00" : BigDecimal.valueOf(bowlConceded * 6.0 / bowlBalls).setScale(2, RoundingMode.HALF_UP).toPlainString();
                        yield name + " has an economy rate of " + eco + " (" + (bowlConceded == 1 ? "1 run" : bowlConceded + " runs") + " in " + (bowlBalls / 6) + "." + (bowlBalls % 6) + " overs).";
                    }
                    default -> name + " has " + (batRuns == 1 ? "1 run" : batRuns + " runs") + " (" + (batBalls == 1 ? "1 ball" : batBalls + " balls") + ", " + (fours == 1 ? "1 four" : fours + " fours") + ", " + (sixes == 1 ? "1 six" : sixes + " sixes") + ") and "
                            + bowlWkts + "/" + bowlConceded + " bowling in this match.";
                };
                yield new ResolvedFact(text, snap, Set.of(name.toLowerCase(Locale.ROOT)), false, false);
            }
            case WIDES -> {
                var wides = scopedBalls.stream().filter(b -> "WIDE".equals(b.extra())).toList();
                int count = wides.size();
                int runs = wides.stream().mapToInt(MatchLedger.BallSummary::runs).sum();
                String text = count == 0
                        ? "There have been 0 wides " + scopeLabel + " (0 runs)."
                        : "There " + (count == 1 ? "has been 1 wide" : "have been " + count + " wides")
                        + " " + scopeLabel + " (" + runs + (runs == 1 ? " run" : " runs") + ").";
                yield new ResolvedFact(text, snap, Set.of("wide"), count > 0, count == 0);
            }
            case NO_BALLS -> {
                var nbs = scopedBalls.stream().filter(b -> b.extra().startsWith("NO_BALL")).toList();
                int count = nbs.size();
                int runs = nbs.stream().mapToInt(MatchLedger.BallSummary::runs).sum();
                String text = count == 0
                        ? "There have been 0 no-balls " + scopeLabel + " (0 runs)."
                        : "There " + (count == 1 ? "has been 1 no-ball" : "have been " + count + " no-balls")
                        + " " + scopeLabel + " (" + runs + (runs == 1 ? " run" : " runs") + ").";
                yield new ResolvedFact(text, snap, Set.of("no-ball"), count > 0, count == 0);
            }
            case BYES -> {
                var byes = scopedBalls.stream().filter(b -> "BYE".equals(b.extra()) || "NO_BALL_BYE".equals(b.extra())).toList();
                int count = byes.size();
                int runs = byes.stream().mapToInt(b -> b.runs() - b.bat()).sum();
                String text = "There " + (count == 1 ? "has been 1 bye" : "have been " + count + " byes")
                        + " " + scopeLabel + " (" + runs + (runs == 1 ? " run" : " runs") + ").";
                yield new ResolvedFact(text, snap, Set.of("bye"), count > 0, count == 0);
            }
            case LEG_BYES -> {
                var lbs = scopedBalls.stream().filter(b -> "LEG_BYE".equals(b.extra()) || "NO_BALL_LEG_BYE".equals(b.extra())).toList();
                int count = lbs.size();
                int runs = lbs.stream().mapToInt(b -> b.runs() - b.bat()).sum();
                String text = "There " + (count == 1 ? "has been 1 leg-bye" : "have been " + count + " leg-byes")
                        + " " + scopeLabel + " (" + runs + (runs == 1 ? " run" : " runs") + ").";
                yield new ResolvedFact(text, snap, Set.of("leg-bye"), count > 0, count == 0);
            }
            case EXTRAS -> {
                int totalRuns = scopedBalls.stream().mapToInt(MatchLedger.BallSummary::runs).sum();
                int batRuns = scopedBalls.stream().mapToInt(MatchLedger.BallSummary::bat).sum();
                int extras = totalRuns - batRuns;
                yield new ResolvedFact("Extras " + scopeLabel + ": " + extras + (extras == 1 ? " run." : " runs."),
                        snap, Set.of("extra"), extras > 0, extras == 0);
            }
            case TEAM_BOUNDARIES -> {
                long fours = scopedBalls.stream().filter(b -> b.bat() == 4).count();
                long sixes = scopedBalls.stream().filter(b -> b.bat() == 6).count();
                String text = switch (plan.stat()) {
                    case SIXES -> "Team sixes " + scopeLabel + ": " + sixes + ".";
                    case FOURS -> "Team fours " + scopeLabel + ": " + fours + ".";
                    default -> "Boundaries " + scopeLabel + ": " + fours + " fours and " + sixes + " sixes (" + (fours + sixes) + " total).";
                };
                yield new ResolvedFact(text, snap, Set.of(), false, false);
            }
            case TOP_SCORER -> {
                String leaderScope = plan.matchedTeamName() != null ? "for " + plan.matchedTeamName() : "in this match";
                var batters = ctx.players().stream()
                        .filter(p -> p.batBalls() > 0 || p.batRuns() > 0)
                        .filter(p -> plan.matchedTeamName() == null || p.teamName().equalsIgnoreCase(plan.matchedTeamName()))
                        .toList();
                if (batters.isEmpty()) yield new ResolvedFact("No batting runs have been recorded yet " + leaderScope + ".", snap, Set.of(), false, true);
                int max = batters.stream().mapToInt(MatchLedger.PlayerStat::batRuns).max().orElse(0);
                var leaders = batters.stream().filter(p -> p.batRuns() == max).toList();
                if (leaders.size() > 1) {
                    var names = leaders.stream().map(p -> p.name() + " (" + p.batRuns() + " runs off " + p.batBalls() + " balls)").toList();
                    yield new ResolvedFact("Tied top scorers " + (plan.matchedTeamName() != null ? "for " + plan.matchedTeamName() + " " : "") + "at " + max + " runs: " + String.join(", ", names) + ".", snap, Set.of(), true, false);
                }
                var top = leaders.getFirst();
                yield new ResolvedFact(top.name() + " (" + top.teamName() + ") is the top scorer with " + top.batRuns()
                        + " runs from " + top.batBalls() + " balls (" + top.fours() + " fours, " + top.sixes() + " sixes).",
                        snap, Set.of(top.name().toLowerCase(Locale.ROOT)), true, false);
            }
            case TOP_BOWLER -> {
                String leaderScope = plan.matchedTeamName() != null ? "for " + plan.matchedTeamName() : "in this match";
                var bowlers = ctx.players().stream()
                        .filter(p -> p.bowlWickets() > 0)
                        .filter(p -> plan.matchedTeamName() == null || p.teamName().equalsIgnoreCase(plan.matchedTeamName()))
                        .toList();
                if (bowlers.isEmpty()) yield new ResolvedFact("No wickets have been taken yet " + leaderScope + ".", snap, Set.of(), false, true);
                int maxW = bowlers.stream().mapToInt(MatchLedger.PlayerStat::bowlWickets).max().orElse(0);
                var leaders = bowlers.stream().filter(p -> p.bowlWickets() == maxW).toList();
                if (leaders.size() > 1) {
                    var names = leaders.stream().map(p -> p.name() + " (" + p.bowlWickets() + "/" + p.bowlConceded() + ")").toList();
                    yield new ResolvedFact("Tied highest wicket takers " + (plan.matchedTeamName() != null ? "for " + plan.matchedTeamName() + " " : "") + "with " + maxW + " wickets: " + String.join(", ", names) + ".", snap, Set.of(), true, false);
                }
                var top = leaders.getFirst();
                yield new ResolvedFact(top.name() + " (" + top.teamName() + ") is the highest wicket taker with " + top.bowlWickets()
                        + (top.bowlWickets() == 1 ? " wicket" : " wickets") + " for " + top.bowlConceded() + " runs.",
                        snap, Set.of(top.name().toLowerCase(Locale.ROOT)), true, false);
            }
            case CURRENT_PLAYERS -> cur.complete()
                    ? new ResolvedFact("Innings " + cur.innings() + " is complete (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets() + ").", snap, Set.of(), false, false)
                    : new ResolvedFact("Batting: " + cur.strikerName() + " (on strike) and " + cur.nonStrikerName() + ". Bowling: " + cur.bowlerName() + ".", snap, Set.of(), false, false);
            case RUN_RATE -> {
                var rrInn = teamInnings != null ? teamInnings : cur;
                String crr = rrInn.currentRate() == null ? "0.00" : rrInn.currentRate().toPlainString();
                String text = rrInn.requiredRate() != null
                        ? rrInn.teamName() + " current run rate is " + crr + " and required run rate is " + rrInn.requiredRate().toPlainString() + "."
                        : rrInn.teamName() + " current run rate is " + crr + (rrInn.innings() == 1 ? " (no required run rate in innings 1)." : ".");
                yield new ResolvedFact(text, snap, Set.of(), false, false);
            }
            case TARGET_REMAINING -> cur.target() == null
                    ? new ResolvedFact("Innings 1 in progress (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets() + "); " + (cur.remainingBalls() == 1 ? "1 legal ball" : cur.remainingBalls() + " legal balls") + " remaining. No target set yet.", snap, Set.of(), false, false)
                    : new ResolvedFact("Target is " + cur.target() + ". " + cur.teamName() + " need " + (cur.remainingRuns() == 1 ? "1 run" : cur.remainingRuns() + " runs") + " from " + (cur.remainingBalls() == 1 ? "1 ball" : cur.remainingBalls() + " balls") + ".", snap, Set.of(), false, false);
            case LAST_WICKET -> {
                var lastOut = ctx.history().stream().filter(b -> b.dismissal() != null).reduce((a, b) -> b).orElse(null);
                yield lastOut == null
                        ? new ResolvedFact("No wickets have fallen yet in this match.", snap, Set.of(), false, true)
                        : new ResolvedFact("Last wicket: " + lastOut.strikerName() + " was " + lastOut.dismissal().toLowerCase(Locale.ROOT) + " off " + lastOut.bowlerName() + " at over " + lastOut.overLabel() + ".",
                        snap, Set.of(lastOut.strikerName().toLowerCase(Locale.ROOT)), true, false);
            }
            case LAST_SIX -> {
                int count = q.contains("last ball") || q.contains("previous ball") ? 1 : 6;
                var recent = ctx.history().subList(Math.max(0, ctx.history().size() - count), ctx.history().size());
                if (recent.isEmpty()) yield new ResolvedFact("No deliveries have been bowled yet.", snap, Set.of(), false, true);
                var items = recent.stream().map(b -> b.overLabel() + ": " + b.runs() + (b.dismissal() != null ? " (W)" : "")).toList();
                yield new ResolvedFact("Recent deliveries: " + String.join(", ", items) + ".", snap, Set.of(), false, false);
            }
            case PARTNERSHIP -> {
                var innBalls = ctx.history().stream().filter(b -> b.innings() == cur.innings()).toList();
                int pRuns = 0, pBalls = 0;
                for (int i = innBalls.size() - 1; i >= 0; i--) {
                    var b = innBalls.get(i);
                    if (b.dismissal() != null) break;
                    pRuns += b.runs();
                    if ("NONE".equals(b.extra()) || "BYE".equals(b.extra()) || "LEG_BYE".equals(b.extra())) pBalls++;
                }
                yield new ResolvedFact("Current partnership is " + (pRuns == 1 ? "1 run" : pRuns + " runs") + " from " + (pBalls == 1 ? "1 ball" : pBalls + " balls") + ".", snap, Set.of(), false, false);
            }
            case PREVIOUS_INNINGS -> {
                var first = ctx.innings().getFirst();
                yield new ResolvedFact("Innings 1: " + first.teamName() + " scored " + first.runs() + "/" + first.wickets() + " in " + first.overs() + " overs.", snap, Set.of(), false, false);
            }
            case RESULT -> new ResolvedFact(
                    ctx.resultText() != null
                            ? ctx.resultText() + "."
                            : "Match in progress (" + cur.teamName() + " " + cur.runs() + "/" + cur.wickets() + " in " + cur.overs() + " overs); no final result yet.",
                    snap, Set.of(), false, false);
            case SCORE -> {
                var sInn = teamInnings != null ? teamInnings : cur;
                yield new ResolvedFact(
                        sInn.teamName() + " are " + sInn.runs() + "/" + sInn.wickets() + " in " + sInn.overs() + " overs (innings " + sInn.innings() + ").",
                        snap, Set.of(), false, false);
            }
            default -> null;
        };
    }

    public static boolean isSemanticallyValid(String answer, ResolvedFact fact) {
        if (answer == null || answer.isBlank() || answer.length() > 360) return false;
        String lower = answer.toLowerCase(Locale.ROOT);
        String core = fact.coreFact().toLowerCase(Locale.ROOT);
        String coreNoDot = core.endsWith(".") ? core.substring(0, core.length() - 1) : core;
        if (!lower.contains(coreNoDot)) return false;
        if (fact.expectsPositiveCount() && Pattern.compile("\\b(no wides|no no-balls|no wickets|0 wides|0 no-balls)\\b").matcher(lower).find()) {
            return false;
        }
        Set<String> allowedNums = new HashSet<>();
        var fm = NUMBER_TOKEN.matcher(fact.coreFact());
        while (fm.find()) allowedNums.add(fm.group());
        var am = NUMBER_TOKEN.matcher(answer);
        while (am.find()) {
            if (!allowedNums.contains(am.group())) return false;
        }
        for (String req : fact.requiredTokens()) {
            if (!lower.contains(req.toLowerCase(Locale.ROOT))) return false;
        }
        return true;
    }
}
