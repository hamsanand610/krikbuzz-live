package com.krikbuzz.live.scoring;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** One cycle. Team and player positions are fixed by the ordered playing elevens. */
final class Score {
    record Player(String id, String name, String role) {}
    record Team(String id, String name, List<Player> players) {
        Team {
            players = List.copyOf(players);
            if (players.size() != 11) throw new IllegalArgumentException("Expected eleven players");
        }

        String at(int index) { return players.get(index).id(); }
    }

    record Frame(int innings, String team, int runs, int wickets, int legalBalls, String overs,
                 int remainingBalls, Integer target, Integer remainingRuns, BigDecimal currentRate,
                 BigDecimal requiredRate, String striker, String nonStriker, String bowler,
                 boolean freeHit, boolean complete) {}
    record Result(String state, String winner, Integer marginRuns, Integer marginWickets) {}

    private final List<Team> teams;
    private final int limit;
    private int number = 1;
    private int runs;
    private int wickets;
    private int balls;
    private int striker;
    private int partner = 1;
    private boolean freeHit;
    private Frame first;

    Score(List<Team> teams, int overs) {
        if (teams.size() != 2 || overs < 1 || overs > 50) throw new IllegalArgumentException();
        this.teams = List.copyOf(teams);
        limit = overs * 6;
    }

    static BigDecimal rate(long runs, long balls, int scale) {
        if (balls == 0) return null;
        return BigDecimal.valueOf(runs * scale).divide(BigDecimal.valueOf(balls), 2, RoundingMode.HALF_UP);
    }

    private boolean finished() {
        return balls == limit || wickets == 10 || (first != null && runs > first.runs());
    }

    Frame current() {
        Team batting = teams.get(number - 1);
        boolean done = finished();
        Integer target = first == null ? null : first.runs() + 1;
        Integer needed = target == null ? null : Math.max(0, target - runs);
        return new Frame(number, batting.id(), runs, wickets, balls, balls / 6 + "." + balls % 6,
                limit - balls, target, needed, rate(runs, balls, 6),
                needed == null || done ? null : rate(needed, limit - balls, 6),
                done ? null : batting.at(striker), done ? null : batting.at(partner),
                done ? null : teams.get(2 - number).at(10 - (balls / 6) % 5), !done && freeHit, done);
    }

    List<Frame> innings() {
        return first == null ? List.of(current()) : List.of(first, current());
    }

    Result result() {
        if (first == null) return new Result("FIRST_INNINGS", null, null, null);
        if (!finished()) return new Result("CHASE", null, null, null);
        if (runs == first.runs()) return new Result("TIE", null, null, null);
        if (runs > first.runs()) return new Result("WON", teams.get(1).id(), null, 10 - wickets);
        return new Result("WON", teams.get(0).id(), first.runs() - runs, null);
    }

    private void swap() {
        int previous = striker;
        striker = partner;
        partner = previous;
    }

    Frame play(Outcome outcome) {
        if (finished()) throw new IllegalStateException("Cycle finished");
        if (freeHit && outcome.dismissal() != null) throw new IllegalArgumentException("Free hit");
        int completed = outcome.bat() + outcome.additional();
        // A penalty can win the match before any running or boundary is scored.
        if (!outcome.legal() && first != null && runs == first.runs() && completed > 0) {
            throw new IllegalArgumentException("Winning penalty ends play immediately");
        }
        if (first != null && completed < 4 && runs + outcome.total() > first.runs() + 1) {
            throw new IllegalArgumentException("Running ends when the target is reached");
        }
        runs += outcome.total();
        if (outcome.dismissal() != null) {
            wickets++;
            if (wickets < 10) striker = wickets + 1;
        }
        if (completed % 2 != 0) swap();
        if (outcome.legal()) {
            freeHit = false;
            if (++balls % 6 == 0) swap();
        } else if (outcome.extra() != Outcome.Extra.WIDE) {
            freeHit = true;
        }
        Frame after = current();
        if (number == 1 && after.complete()) {
            first = after;
            number = 2;
            runs = wickets = balls = striker = 0;
            partner = 1;
            freeHit = false;
        }
        return after;
    }
}
