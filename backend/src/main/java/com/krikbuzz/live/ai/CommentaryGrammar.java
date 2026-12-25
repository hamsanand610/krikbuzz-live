package com.krikbuzz.live.ai;

/** Builds a factual GBNF grammar tailored to a single delivery's stored data. */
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
            String how = esc(p.dismissal().toLowerCase());
            eventRule = "(\"OUT! \" " + striker + " \" is \" " + how + " \" off \" " + bowler
                    + " \" in over \" " + over + " \".\" | \"Wicket! \" " + bowler + " \" dismisses \" "
                    + striker + " \" (\" " + how + " \") in over \" " + over + " \".\")";
        } else if ("WIDE".equals(p.extra())) {
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " (\", wide ball, \" | \", called wide, \") " + runWord + " \" (illegal delivery).\"";
        } else if (p.extra().startsWith("NO_BALL")) {
            String extraNote = p.bat() > 0
                    ? esc(p.bat() + " off the bat, " + p.runs() + " total runs")
                    : runWord;
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " \", no-ball, \" " + extraNote + " \" (illegal delivery, free hit next).\"";
        } else if ("BYE".equals(p.extra())) {
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " (\", \" " + runWord + " \" via byes\" | \", byes for \" " + runWord + ") \" (team extras).\"";
        } else if ("LEG_BYE".equals(p.extra())) {
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " (\", \" " + runWord + " \" via leg-byes\" | \", leg-byes for \" " + runWord + ") \" (team extras).\"";
        } else if (p.bat() == 6) {
            eventRule = "(\"SIX! \" | \"Maximum! \") " + striker + " \" scores 6 runs off \" "
                    + bowler + " \" in over \" " + over + " \"!\"";
        } else if (p.bat() == 4) {
            eventRule = "(\"FOUR! \" | \"Boundary! \") " + striker + " \" scores 4 runs off \" "
                    + bowler + " \" in over \" " + over + " \".\"";
        } else if (p.runs() == 0) {
            eventRule = bowler + " \" to \" " + striker + " \" in over \" " + over
                    + " (\", dot ball, 0 runs.\" | \", no run scored.\")";
        } else {
            eventRule = striker + " (\" scores \" | \" adds \") " + runWord
                    + " \" off \" " + bowler + " \" in over \" " + over + " \".\"";
        }

        return "root ::= " + eventRule + "\n";
    }
}
