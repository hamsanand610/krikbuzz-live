package com.krikbuzz.live.ai;

/** Builds a GBNF grammar tailored to a single verified delivery's immutable facts. */
public final class CommentaryGrammar {
    private CommentaryGrammar() {}

    private static String esc(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    public static String forDelivery(AiProvider.CommentaryPrompt p) {
        String bowler = esc(p.bowler());
        String striker = esc(p.striker());
        String over = esc(p.overLabel());
        String runWord = p.runs() == 1 ? "\"1 run\"" : esc(p.runs() + " runs");

        String eventRule;
        if (p.dismissal() != null) {
            String how = switch (p.dismissal()) {
                case "BOWLED" -> "(\"bowled\" | \"clean bowled\")";
                case "CAUGHT" -> "(\"caught\" | \"caught out\")";
                case "LBW" -> "(\"lbw\" | \"trapped lbw\")";
                default -> esc(p.dismissal().toLowerCase());
            };
            eventRule = "(\"OUT, \" | \"Wicket! \") " + striker + " \" is \" " + how
                    + " \" off \" " + bowler + " \" in over \" " + over + " \".\"";
        } else if ("WIDE".equals(p.extra())) {
            eventRule = bowler + " \" bowls a wide to \" " + striker + " \" in over \" " + over
                    + " \", adding \" " + runWord + " \" (illegal delivery).\"";
        } else if (p.extra().startsWith("NO_BALL")) {
            String extraNote = p.bat() > 0
                    ? esc(p.bat() + " off the bat and " + p.runs() + " total runs")
                    : runWord;
            eventRule = bowler + " \" oversteps for a no-ball to \" " + striker + " \" in over \" " + over
                    + " \", \" " + extraNote + " \" (free hit next).\"";
        } else if ("BYE".equals(p.extra())) {
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " \", \" " + runWord + " \" via byes (team extras).\"";
        } else if ("LEG_BYE".equals(p.extra())) {
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " \", \" " + runWord + " \" via leg-byes (team extras).\"";
        } else if (p.bat() == 6) {
            String verb = "(\"launches\" | \"clears the rope off\" | \"strikes a huge six off\" | \"smashes\")";
            eventRule = "(\"SIX! \" | \"Maximum! \") " + striker + " \" \" " + verb + " \" \" "
                    + bowler + " \" for 6 runs in over \" " + over + " \"!\"";
        } else if (p.bat() == 4) {
            String verb = "(\"drives\" | \"finds the boundary off\" | \"cracks a four off\" | \"punches\")";
            eventRule = "(\"FOUR! \" | \"Boundary! \") " + striker + " \" \" " + verb + " \" \" "
                    + bowler + " \" for 4 runs in over \" " + over + " \".\"";
        } else if (p.runs() == 0) {
            String action = "(\"defends solidly\" | \"plays a dot ball\" | \"leaves it alone\" | \"blocks cleanly\")";
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " \", \" " + action + " \" for 0 runs.\"";
        } else {
            String action = p.runs() == 1
                    ? "(\"rotates the strike for 1 run\" | \"tucks a single for 1 run\" | \"pushes a quick 1 run\")"
                    : "(\"runs hard for \" " + runWord + " | \"collects \" " + runWord + " | \"picks up \" " + runWord + ")";
            eventRule = striker + " \" \" " + action + " \" off \" " + bowler + " \" in over \" " + over + " \".\"";
        }

        return "root ::= " + eventRule + "\n";
    }
}
