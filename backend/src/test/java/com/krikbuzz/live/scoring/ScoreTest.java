package com.krikbuzz.live.scoring;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static com.krikbuzz.live.scoring.Outcome.Extra.*;
import static org.junit.jupiter.api.Assertions.*;

class ScoreTest {
    private static final Outcome OUT = new Outcome(0, NONE, 0, Outcome.Dismissal.BOWLED);

    private Score.Team team(String name) {
        return new Score.Team(name, name, IntStream.range(0, 11)
                .mapToObj(n -> new Score.Player(name + n, name, "player")).toList());
    }

    private Score game(int overs) { return new Score(List.of(team("A"), team("B")), overs); }
    private Outcome bat(int runs) { return new Outcome(runs, NONE, 0, null); }

    @Test
    void batAndOver() {
        var score = game(20);
        for (int runs : new int[]{0,1,2,3,4}) score.play(bat(runs));
        assertEquals("0.5", score.current().overs());
        var after = score.play(bat(6));
        assertEquals("1.0", after.overs());
        assertEquals("A1", after.striker());
        assertEquals("B9", after.bowler());
        assertEquals(114, after.remainingBalls());
        assertEquals("16.00", after.currentRate().toString());
        assertEquals("266.67", Score.rate(16, 6, 100).toString());
        assertNull(Score.rate(4, 0, 6));
    }

    @Test
    void extrasRotateOnCompletedRunsOnly() {
        var score = game(20);
        assertEquals("A0", score.play(new Outcome(0, WIDE, 0, null)).striker());
        assertEquals("A1", score.play(new Outcome(0, WIDE, 1, null)).striker());
        assertEquals("A0", score.play(new Outcome(1, NO_BALL, 0, null)).striker());
        score.play(new Outcome(0, NO_BALL_LEG_BYE, 2, null));
        score.play(new Outcome(0, WIDE, 0, null));
        assertEquals(0, score.current().legalBalls());
        assertThrows(IllegalArgumentException.class, () -> score.play(OUT));
        assertEquals("A1", score.play(new Outcome(0, BYE, 1, null)).striker());
        var after = score.play(new Outcome(0, LEG_BYE, 2, null));
        assertEquals(12, after.runs());
        assertEquals(2, after.legalBalls());
        assertFalse(after.freeHit());
        assertThrows(IllegalArgumentException.class, () -> new Outcome(1, WIDE, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new Outcome(0, NO_BALL, 0, OUT.dismissal()));
    }

    @Test
    void tenthWicketEndsInnings() {
        var score = game(20);
        for (int i = 0; i < 5; i++) score.play(bat(0));
        assertEquals("A1", score.play(OUT).striker());
        assertEquals("A2", score.current().nonStriker());
        for (int i = 1; i < 10; i++) score.play(OUT);
        assertTrue(score.innings().getFirst().complete());
        assertEquals(2, score.current().innings());
        assertEquals(1, score.current().target());
        assertEquals(120, score.current().remainingBalls());
        assertThrows(IllegalArgumentException.class, () -> score.play(new Outcome(4, NO_BALL, 0, null)));
        score.play(new Outcome(0, WIDE, 0, null));
        assertEquals(10, score.result().marginWickets());
        assertThrows(IllegalStateException.class, () -> score.play(bat(0)));
    }

    @Test
    void chaseAndRates() {
        var score = game(1);
        for (int i = 0; i < 6; i++) score.play(bat(1));
        assertEquals("7.00", score.current().requiredRate().toString());
        assertEquals(3, score.play(bat(4)).remainingRuns());
        assertEquals("3.60", score.current().requiredRate().toString());
        assertEquals(10, score.play(bat(6)).runs());
        assertEquals("B", score.result().winner());
    }

    @Test
    void fullLengthTieAndDefence() {
        for (int lead : new int[]{0, 1}) {
            var score = game(20);
            score.play(bat(lead));
            for (int i = 1; i < 240; i++) score.play(bat(0));
            assertEquals("20.0", score.current().overs());
            assertEquals(lead == 0 ? "TIE" : "WON", score.result().state());
            if (lead == 1) assertEquals(1, score.result().marginRuns());
        }
    }
}
