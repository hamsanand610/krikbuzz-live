package com.krikbuzz.live.scoring;

import java.util.random.RandomGenerator;

import static com.krikbuzz.live.scoring.Outcome.Extra.*;

final class DemoOutcomes {
    private DemoOutcomes() {}

    static Outcome draw(Score.Frame frame, RandomGenerator random) {
        int roll = random.nextInt(1000);
        int needed = frame.remainingRuns() == null ? Integer.MAX_VALUE : frame.remainingRuns();
        if (roll < 36) return new Outcome(0, WIDE, needed > 1 && random.nextInt(10) == 0 ? 1 : 0, null);
        if (roll < 49) {
            int bat = needed == 1 ? 0 : random.nextBoolean() ? 1 : 0;
            return new Outcome(bat, NO_BALL, 0, null);
        }
        if (roll < 71) return new Outcome(0, roll < 57 ? BYE : LEG_BYE, 1, null);
        if (roll < 122 && !frame.freeHit()) {
            var dismissal = switch (random.nextInt(10)) {
                case 0, 1 -> Outcome.Dismissal.BOWLED;
                case 2 -> Outcome.Dismissal.LBW;
                default -> Outcome.Dismissal.CAUGHT;
            };
            return new Outcome(0, NONE, 0, dismissal);
        }
        int bat = roll < 415 ? 0 : roll < 736 ? 1 : roll < 821 ? 2 : roll < 830 ? 3 : roll < 945 ? 4 : 6;
        if (frame.freeHit() && roll < 122) bat = 4;
        return new Outcome(bat < 4 ? Math.min(bat, needed) : bat, NONE, 0, null);
    }
}
