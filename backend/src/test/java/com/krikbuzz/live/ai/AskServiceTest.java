package com.krikbuzz.live.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.live.scoring.MatchLedger;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class AskServiceTest {
    private static MatchLedger.AskContext sampleContext() {
        var inn1 = new MatchLedger.InningsDetail(1, "Coral Reef Comets", 150, 5, 120, "20.0", 0,
                null, null, new BigDecimal("7.50"), null, null, null, null, true);
        var inn2 = new MatchLedger.InningsDetail(2, "Silver Ridge Kites", 84, 2, 60, "10.0", 60,
                151, 67, new BigDecimal("8.40"), new BigDecimal("6.70"),
                "Veyan Sol", "Kavi Vann", "Orin Gale", false);
        var players = List.of(
                new MatchLedger.PlayerStat("p1", "Veyan Sol", "BATTER", "Silver Ridge Kites", 2,
                        48, 30, 5, 2, new BigDecimal("160.00"), 0, 0, 0, null),
                new MatchLedger.PlayerStat("p2", "Kavi Vann", "BATTER", "Silver Ridge Kites", 2,
                        28, 22, 3, 1, new BigDecimal("127.27"), 0, 0, 0, null),
                new MatchLedger.PlayerStat("p3", "Orin Gale", "BOWLER", "Coral Reef Comets", 2,
                        0, 0, 0, 0, null, 2, 24, 18, new BigDecimal("8.00"))
        );
        var history = List.of(
                new MatchLedger.BallSummary(1, 2, "0.1", "Orin Gale", "Veyan Sol", 4, 4, "NONE", null),
                new MatchLedger.BallSummary(2, 2, "0.2", "Orin Gale", "Kavi Vann", 0, 0, "NONE", "BOWLED")
        );
        return new MatchLedger.AskContext("demo", 1, 20, null, List.of(inn1, inn2), players, history);
    }

    @Test
    void resolvesSupportedFactsAndRefusesUnsupported() {
        var ctx = sampleContext();
        assertTrue(AskService.resolveFacts(ctx, "Who is the top scorer?").contains("Veyan Sol"));
        assertTrue(AskService.resolveFacts(ctx, "Who is the highest wicket taker?").contains("Orin Gale"));
        assertTrue(AskService.resolveFacts(ctx, "What is the target and remaining runs?").contains("67"));
        assertTrue(AskService.resolveFacts(ctx, "What was the last wicket?").contains("Kavi Vann"));
        assertNull(AskService.resolveFacts(ctx, "Who won the 2011 World Cup?"));
        assertNull(AskService.resolveFacts(ctx, "What is the weather forecast?"));
    }

    @Test
    void rejectsInventedNumbersInLlmResponse() {
        String facts = "Veyan Sol is the top scorer with 48 runs from 30 balls.";
        assertTrue(AskService.isGroundedAnswer("Veyan Sol leads with 48 runs off 30 balls.", facts));
        assertFalse(AskService.isGroundedAnswer("Veyan Sol leads with 99 runs off 30 balls.", facts));
    }
}
