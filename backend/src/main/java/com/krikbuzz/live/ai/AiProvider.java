package com.krikbuzz.live.ai;

public interface AiProvider {
    record CommentaryPrompt(
            String overLabel,
            int overNo,
            int ballInOver,
            String bowler,
            String striker,
            int runs,
            int bat,
            String extra,
            int additional,
            String dismissal,
            String summary) {}

    String name();

    boolean isAvailable();

    String generateCommentary(CommentaryPrompt prompt, int attempt) throws Exception;

    String answerQuestion(String question, String verifiedFacts, String grammar) throws Exception;

    default String moderateMessage(String normalizedText) throws Exception {
        throw new UnsupportedOperationException("Moderation not supported by " + name());
    }
}
