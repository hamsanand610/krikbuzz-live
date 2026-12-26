package com.krikbuzz.live.ai;

/**
 * Builds constrained GBNF grammars that permit natural-language framing
 * while strictly locking verified match facts (entities, values, units, innings).
 */
public final class AskGrammar {
    private AskGrammar() {}

    private static String esc(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    public static String forFact(String coreFact) {
        String escaped = esc(coreFact);
        String prefix = "(\"\" | \"Based on stored match data, \" | \"According to the live scorecard, \" "
                + "| \"From the match ledger: \" | \"Here is the latest verified update: \")";
        String trimmed = coreFact.endsWith(".") ? esc(coreFact.substring(0, coreFact.length() - 1)) : escaped;
        return "root ::= " + prefix + " ((" + escaped + ") | (" + trimmed + " \" (verified from stored data).\"))" + "\n";
    }

    public static String forInningsNarrative(String team, String score, String overs, int innings,
                                             String h1, String h2, String h3) {
        String lead = "(\"Innings " + innings + " wrap: \" | \"" + team.replace("\"", "\\\"")
                + " finished on " + score + " in " + overs + " overs. \" | \"At the end of innings " + innings + ", \")";
        String body1 = "(" + esc(h1) + " \" \" " + esc(h2) + " \" \" " + esc(h3) + ")";
        String body2 = "(" + esc(team + " posted " + score + " (" + overs + " ov). ") + esc(h1) + " \" \" " + esc(h2) + ")";
        return "root ::= " + lead + " (" + body1 + " | " + body2 + ")\n";
    }
}
