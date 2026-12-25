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
    private static final Pattern DISMISSAL_WORDS = Pattern.compile("\\b(out|wicket|bowled|caught|lbw|dismissed)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SIX_WORDS = Pattern.compile("\\b(six|sixer|maximum)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOUR_WORDS = Pattern.compile("\\b(four|boundary)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTCOME_WORDS = Pattern.compile(
            "\\b(dot|single|double|triple|run|runs|four|six|boundary|maximum|wide|no-ball|no ball|bye|leg bye|leg-bye|out|wicket|bowled|caught|lbw)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HALLUCINATED_WORDS = Pattern.compile(
            "\\b(win|winning|won|victory|defeat|lost|behind|deep|midwicket|covers|slip|gully|"
                    + "record|career|century|fifty|maximum score|her maximum|his maximum)\\b",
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
            int overNo = (priorLegal / 6) + 1;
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
        String lower = text.toLowerCase(Locale.ROOT);

        boolean mentionsParticipant = mentionsName(lower, p.striker()) || mentionsName(lower, p.bowler());
        if (!mentionsParticipant) return false;

        Set<Integer> allowedNumbers = new HashSet<>(List.of(
                p.runs(), p.bat(), p.additional(), p.overNo(), p.ballInOver()));
        var matcher = NUMBER_TOKEN.matcher(text);
        while (matcher.find()) {
            int val = Integer.parseInt(matcher.group());
            if (!allowedNumbers.contains(val)) return false;
        }

        if (p.dismissal() == null && DISMISSAL_WORDS.matcher(text).find()) return false;
        if (p.dismissal() != null && (FOUR_WORDS.matcher(text).find() || SIX_WORDS.matcher(text).find())) return false;
        if (p.bat() != 6 && SIX_WORDS.matcher(text).find()) return false;
        if (p.bat() != 4 && FOUR_WORDS.matcher(text).find()) return false;
        if (HALLUCINATED_WORDS.matcher(text).find()) return false;
        if (!OUTCOME_WORDS.matcher(text).find()) return false;
        if (text.endsWith(",") || text.endsWith(":") || text.toLowerCase(Locale.ROOT).endsWith(" to")) return false;
        String[] words = lower.split("\\s+");
        if (words.length >= 6) {
            for (int i = 0; i <= words.length - 6; i++) {
                if (words[i].equals(words[i + 3]) && words[i + 1].equals(words[i + 4]) && words[i + 2].equals(words[i + 5])) {
                    return false;
                }
            }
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

    public boolean processJob(String matchId, long seq, int currentAttempts) {
        var prompt = buildPrompt(matchId, seq);
        if (prompt == null) {
            repo.markRetryOrFailed(matchId, seq, 3);
            return false;
        }
        try {
            String generated = provider.generateCommentary(prompt);
            if (isValid(generated, prompt)) {
                repo.markReady(matchId, seq, generated, provider.name());
                events.publishEvent(new CommittedCommentary("commentary", matchId, seq, generated, provider.name()));
                return true;
            }
        } catch (Exception ignored) {
            // Bounded retry handles transient provider unavailability.
        }
        repo.markRetryOrFailed(matchId, seq, currentAttempts + 1);
        return false;
    }
}
