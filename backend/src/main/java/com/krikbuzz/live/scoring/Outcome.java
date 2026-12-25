package com.krikbuzz.live.scoring;

import java.util.Objects;

public record Outcome(int bat, Extra extra, int additional, Dismissal dismissal) {
    public enum Extra { NONE, WIDE, NO_BALL, BYE, LEG_BYE, NO_BALL_BYE, NO_BALL_LEG_BYE }
    public enum Dismissal { BOWLED, CAUGHT, LBW }

    public Outcome {
        Objects.requireNonNull(extra);
        boolean offBat = extra == Extra.NONE || extra == Extra.NO_BALL;
        if (bat < 0 || bat > 6 || bat == 5 || additional < 0 || additional > 4
                || (!offBat && bat != 0) || (offBat && additional != 0)
                || (!offBat && extra != Extra.WIDE && additional == 0)
                || (dismissal != null && (extra != Extra.NONE || bat != 0))) {
            throw new IllegalArgumentException("Unsupported delivery");
        }
    }

    public boolean legal() {
        return extra == Extra.NONE || extra == Extra.BYE || extra == Extra.LEG_BYE;
    }

    public int total() {
        return bat + additional + (legal() ? 0 : 1);
    }
}
