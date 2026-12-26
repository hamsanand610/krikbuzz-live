package com.krikbuzz.live.ai;

/**
 * Builds a constrained GBNF grammar that permits concise natural-language framing
 * while strictly locking the verified match fact (entities, values, units, innings).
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
        // Avoid double period if coreFact already ends with a period.
        String trimmed = coreFact.endsWith(".") ? esc(coreFact.substring(0, coreFact.length() - 1)) : escaped;
        return "root ::= " + prefix + " ((" + escaped + ") | (" + trimmed + " \" (verified from stored data).\"))" + "\n";
    }
}
