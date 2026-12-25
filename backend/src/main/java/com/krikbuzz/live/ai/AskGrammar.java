package com.krikbuzz.live.ai;

/** Builds a constrained GBNF grammar that locks verified match facts during LLM phrasing. */
public final class AskGrammar {
    private AskGrammar() {}

    private static String esc(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    public static String forFact(String coreFact) {
        String escaped = esc(coreFact);
        return "root ::= (\"\" | \"Based on stored match data, \" | \"According to the live scorecard, \") "
                + escaped + "\n";
    }
}
