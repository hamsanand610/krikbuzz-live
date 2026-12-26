package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.CommittedCommentary;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class CommentaryService {
    private static final Pattern NUMBER_TOKEN = Pattern.compile("\\d+");
    private static final Pattern TRIPLE_DOT_NUMBER = Pattern.compile("\\d+\\.\\d+\\.\\d+");
    private static final Pattern DISMISSAL_WORDS = Pattern.compile(
            "\\b(out|wicket|bowled|caught|lbw|dismissed)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SIX_WORDS = Pattern.compile("\\b(six|sixer|maximum)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOUR_WORDS = Pattern.compile("\\b(four|boundary)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTCOME_WORDS = Pattern.compile(
            "\\b(dot|single|double|triple|run|runs|four|six|boundary|maximum|wide|no-ball|no ball|bye|leg bye|leg-bye|out|wicket|bowled|caught|lbw)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HALLUCINATED_WORDS = Pattern.compile(
            "\\b(toss|elected|pitch|weather|crowd|stadium|ground|series|tournament|trophy|"
                    + "win|winning|won|victory|defeat|lost|behind|deep|midwicket|covers|slip|gully|"
                    + "long-on|long-off|square leg|fine leg|record|career|century|fifty|half-century|"
                    + "maximum score|her maximum|his maximum|innings|chase|strikeout|wickets|advance|"
                    + "partnership|five|seven|eight|nine|ten|first|second)\\b",
            Pattern.CASE_INSENSITIVE);

    private final JdbcTemplate db;
    private final CommentaryRepository repo;
    private final AiProvider provider;
    private final ApplicationEventPublisher events;

    public CommentaryService(
            JdbcTemplate db,
            CommentaryRepository repo,
            AiProvider provider,
            ApplicationEventPublisher events) {
        this.db = db;
        this.repo = repo;
        this.provider = provider;
        this.events = events;
    }

    public AiProvider.CommentaryPrompt buildPrompt(String matchId, long seq) {
        var rows = db.query("""
                SELECT d.cycle, d.innings_no, d.bat, d.extra, d.additional, d.dismissal,
                       s.name AS striker_name, b.name AS bowler_name,
                       (SELECT count(*) FROM deliveries p
                        WHERE p.match_id = d.match_id AND p.cycle = d.cycle
                          AND p.innings_no = d.innings_no AND p.seq < d.seq
                          AND p.extra IN ('NONE','BYE','LEG_BYE')) AS prior_legal
                FROM deliveries d
                JOIN players s ON s.id = d.striker
                JOIN players b ON b.id = d.bowler
                WHERE d.match_id = ? AND d.seq = ?
                """, (r, i) -> {
            int bat = r.getInt("bat");
            String extra = r.getString("extra");
            int additional = r.getInt("additional");
            String dismissal = r.getString("dismissal");
            int runs = bat + additional + ("NONE".equals(extra) || "BYE".equals(extra) || "LEG_BYE".equals(extra) ? 0 : 1);
            int priorLegal = r.getInt("prior_legal");
            // Matches frontend timeline() over.ball convention (0.1..0.6 for first over).
            int overNo = priorLegal / 6;
            int ballInOver = (priorLegal % 6) + 1;
            String overLabel = overNo + "." + ballInOver;
            String summary = describeOutcome(bat, extra, additional, dismissal, runs);
            return new AiProvider.CommentaryPrompt(
                    overLabel, overNo, ballInOver,
                    r.getString("bowler_name"), r.getString("striker_name"),
                    runs, bat, extra, additional, dismissal, summary);
        }, matchId, seq);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    static String describeOutcome(int bat, String extra, int additional, String dismissal, int runs) {
        if (dismissal != null) return "OUT (" + dismissal.toLowerCase(Locale.ROOT) + ", wicket)";
        if (!"NONE".equals(extra)) {
            return extra.toLowerCase(Locale.ROOT).replace('_', ' ') + ", " + runs + (runs == 1 ? " run" : " runs");
        }
        return switch (bat) {
            case 0 -> "dot ball, 0 runs";
            case 1 -> "single, 1 run";
            case 4 -> "four runs, boundary";
            case 6 -> "six runs, maximum";
            default -> bat + " runs";
        };
    }

    public static boolean isValid(String text, AiProvider.CommentaryPrompt p) {
        if (text == null || text.isBlank() || text.length() > 180) return false;
        if (!(text.endsWith(".") || text.endsWith("!"))) return false;
        if (text.contains(":") || TRIPLE_DOT_NUMBER.matcher(text).find()) return false;

        String lower = text.toLowerCase(Locale.ROOT);
        if (!mentionsName(lower, p.striker()) && !mentionsName(lower, p.bowler())) return false;
        if (hasUnexpectedRepeatedNameToken(lower, p.striker(), p.bowler())) return false;

        Set<Integer> allowedNumbers = new HashSet<>(List.of(
                p.runs(), p.bat(), p.additional(), p.overNo(), p.ballInOver()));
        var matcher = NUMBER_TOKEN.matcher(text);
        while (matcher.find()) {
            int val = Integer.parseInt(matcher.group());
            if (!allowedNumbers.contains(val)) return false;
        }

        if (p.dismissal() == null && DISMISSAL_WORDS.matcher(text).find()) return false;
        if (p.dismissal() != null) {
            if (FOUR_WORDS.matcher(text).find() || SIX_WORDS.matcher(text).find()) return false;
            if (!lower.contains(p.dismissal().toLowerCase(Locale.ROOT))) return false;
        }
        if ("WIDE".equals(p.extra()) && !lower.contains("wide")) return false;
        if (!"WIDE".equals(p.extra()) && lower.contains("wide")) return false;
        if (p.extra().startsWith("NO_BALL") && !lower.contains("no-ball")) return false;
        if (!p.extra().startsWith("NO_BALL") && lower.contains("no-ball")) return false;
        if ("BYE".equals(p.extra()) && !lower.contains("bye")) return false;
        if ("LEG_BYE".equals(p.extra()) && !lower.contains("leg-bye")) return false;
        if (p.bat() != 6 && SIX_WORDS.matcher(text).find()) return false;
        if (p.bat() != 4 && FOUR_WORDS.matcher(text).find()) return false;
        if (p.runs() != 1 && Pattern.compile("\\b(one|single)\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) return false;
        if (p.runs() != 2 && Pattern.compile("\\b(two|double)\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) return false;
        if (p.runs() != 3 && Pattern.compile("\\b(three|triple)\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) return false;
        if (HALLUCINATED_WORDS.matcher(text).find()) return false;
        if (!OUTCOME_WORDS.matcher(text).find()) return false;

        String[] words = lower.replaceAll("[^a-z0-9\\s]", "").split("\\s+");
        Set<String> bigrams = new HashSet<>();
        for (int i = 0; i < words.length - 1; i++) {
            if (words[i].isEmpty() || words[i + 1].isEmpty()) continue;
            String bg = words[i] + " " + words[i + 1];
            if (!bigrams.add(bg)) return false;
        }
        return true;
    }

    private static boolean mentionsName(String lowerText, String fullName) {
        if (fullName == null) return false;
        for (String part : fullName.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (part.length() >= 3 && lowerText.contains(part)) return true;
        }
        return false;
    }

    private static boolean hasUnexpectedRepeatedNameToken(String lowerText, String striker, String bowler) {
        String combined = ((striker == null ? "" : striker) + " " + (bowler == null ? "" : bowler))
                .toLowerCase(Locale.ROOT);
        String[] words = lowerText.replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
        String[] expectedWords = combined.replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
        for (String token : expectedWords) {
            if (token.length() < 3) continue;
            int expected = 0;
            for (String w : expectedWords) if (w.equals(token)) expected++;
            int actual = 0;
            for (String w : words) if (w.equals(token)) actual++;
            if (actual > expected) return true;
        }
        return false;
    }

    public int auditAndRepair(String matchId, int limit) {
        repo.backfillMissingDeliveries(matchId, limit);
        int repaired = 0;
        for (var row : repo.recentReady(matchId, limit)) {
            var prompt = buildPrompt(matchId, row.seq());
            if (prompt == null || !isValid(row.text(), prompt)) {
                repo.resetToPending(matchId, row.seq(), "repaired_invalid");
                repaired++;
            }
        }
        return repaired;
    }

    public boolean processJob(String matchId, long seq, int currentAttempts) {
        var prompt = buildPrompt(matchId, seq);
        if (prompt == null) {
            repo.markRetryOrFailed(matchId, seq, 5, "missing_delivery");
            return false;
        }
        try {
            String generated = provider.generateCommentary(prompt, currentAttempts);
            if (isValid(generated, prompt)) {
                if (repo.markReady(matchId, seq, generated, provider.name())) {
                    events.publishEvent(new CommittedCommentary("commentary", matchId, seq, generated, provider.name()));
                }
                return true;
            }
            repo.markRetryOrFailed(matchId, seq, currentAttempts + 1, "validation_rejected");
        } catch (Exception ex) {
            repo.markRetryOrFailed(matchId, seq, currentAttempts + 1, "provider_unavailable");
        }
        return false;
    }
}
