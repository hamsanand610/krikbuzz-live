package com.krikbuzz.live.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.live.scoring.MatchLedger;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

class InningsSummaryServiceTest {
    private static MatchLedger.AskContext fullContext() {
        var inn1 = new MatchLedger.InningsDetail(1, "Coral Reef Comets", 150, 5, 120, "20.0", 0,
                null, null, new BigDecimal("7.50"), null, null, null, null, true);
        var inn2 = new MatchLedger.InningsDetail(2, "Silver Ridge Kites", 151, 4, 108, "18.0", 12,
                151, 0, new BigDecimal("8.39"), null, null, null, null, true);
        var players = List.of(
                new MatchLedger.PlayerStat("p1", "Esha Merin", "BATTER", "Coral Reef Comets", 1,
                        62, 38, 7, 2, new BigDecimal("163.16"), 0, 0, 0, null),
                new MatchLedger.PlayerStat("p2", "Zane Reed", "BOWLER", "Silver Ridge Kites", 1,
                        0, 0, 0, 0, null, 3, 24, 24, new BigDecimal("6.00"))
        );
        var history = List.of(
                new MatchLedger.BallSummary(1, 1, "0.1", "Zane Reed", "Esha Merin", 4, 4, "NONE", null),
                new MatchLedger.BallSummary(2, 1, "0.2", "Zane Reed", "Esha Merin", 6, 6, "NONE", null),
                new MatchLedger.BallSummary(3, 1, "1.1", "Zane Reed", "Esha Merin", 1, 0, "WIDE", null)
        );
        return new MatchLedger.AskContext("demo", 7, 20, "Silver Ridge Kites won by 6 wickets",
                List.of(inn1, inn2), players, history);
    }

    @Test
    void computesExactlyThreeDistinctVerifiedHighlights() {
        var ctx = fullContext();
        var h1 = InningsSummaryService.computeThreeHighlights(ctx, ctx.innings().getFirst());
        assertEquals(3, h1.size());
        assertEquals("Top batter", h1.get(0).title());
        assertTrue(h1.get(0).detail().contains("Esha Merin"));
        assertEquals("Best bowling", h1.get(1).title());
        assertTrue(h1.get(1).detail().contains("Zane Reed"));
        assertEquals("Most productive over", h1.get(2).title());
        assertTrue(h1.get(2).detail().contains("Over 1"));
    }

    @Test
    void handlesShortLowScoringInningsWithExactlyThreeHighlights() {
        var inn1 = new MatchLedger.InningsDetail(1, "Coral Reef Comets", 0, 0, 0, "0.0", 120,
                null, null, new BigDecimal("0.00"), null, null, null, null, true);
        var ctx = new MatchLedger.AskContext("demo", 8, 20, null, List.of(inn1), List.of(), List.of());
        var h = InningsSummaryService.computeThreeHighlights(ctx, inn1);
        assertEquals(3, h.size());
    }

    @Test
    void providerOutageFallsBackHonestlyToVerifiedLabel() {
        var db = Mockito.mock(JdbcTemplate.class);
        var ledger = Mockito.mock(MatchLedger.class);
        Mockito.when(ledger.askContext("demo")).thenReturn(fullContext());
        var offline = new AiProvider() {
            @Override public String name() { return "llamacpp:offline"; }
            @Override public boolean isAvailable() { return false; }
            @Override public String generateCommentary(CommentaryPrompt p, int a) { throw new RuntimeException("off"); }
            @Override public String answerQuestion(String q, String f, String g) { throw new RuntimeException("off"); }
        };
        var svc = new InningsSummaryService(db, ledger, offline, new ObjectMapper());
        var res = svc.generateAndPersist("demo", 7, 1);
        assertNotNull(res);
        assertEquals("verified", res.provider());
        assertEquals(3, res.highlights().size());
    }
}
