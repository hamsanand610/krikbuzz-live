package com.krikbuzz.live.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommentaryServiceTest {
    @Test
    void acceptsGroundedCommentaryAndRejectsHallucinationsAndRepetitions() {
        var sixPrompt = new AiProvider.CommentaryPrompt(
                "2.4", 2, 4, "Orin Gale", "Veyan Sol", 6, 6, "NONE", 0, null, "six runs, maximum");
        assertTrue(CommentaryService.isValid("SIX! Veyan Sol launches Orin Gale for 6 runs in over 2.4!", sixPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol hits 50 runs!", sixPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol is bowled out!", sixPrompt));
        assertFalse(CommentaryService.isValid("Someone hits a boundary.", sixPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol launches Orin Gale for 6 runs", sixPrompt));
        assertFalse(CommentaryService.isValid("Over 2.4:6 Veyan Sol hits six.", sixPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol won the toss and hit six.", sixPrompt));

        var dotPrompt = new AiProvider.CommentaryPrompt(
                "0.1", 0, 1, "Orin Gale", "Veyan Sol", 0, 0, "NONE", 0, null, "dot ball, 0 runs");
        assertTrue(CommentaryService.isValid("Orin Gale to Veyan Sol in over 0.1, plays a dot ball for 0 runs.", dotPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol hits a four off Orin Gale.", dotPrompt));
        assertFalse(CommentaryService.isValid("Orin Gale to Veyan Sol, Orin Gale to Veyan Sol.", dotPrompt));
        assertFalse(CommentaryService.isValid("Dot ball 0.1.1 from Orin Gale.", dotPrompt));

        var outPrompt = new AiProvider.CommentaryPrompt(
                "3.2", 3, 2, "Orin Gale", "Veyan Sol", 0, 0, "NONE", 0, "BOWLED", "OUT (bowled, wicket)");
        assertTrue(CommentaryService.isValid("OUT, Veyan Sol is bowled off Orin Gale in over 3.2.", outPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol hits a six off Orin Gale.", outPrompt));
        assertFalse(CommentaryService.isValid("Orin Gale bowls Veyan Sol, winning the match.", outPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol caught behind off Orin Gale.", outPrompt));

        var widePrompt = new AiProvider.CommentaryPrompt(
                "1.1", 1, 1, "Orin Gale", "Veyan Sol", 1, 0, "WIDE", 0, null, "wide, 1 run");
        assertTrue(CommentaryService.isValid("Orin Gale bowls a wide to Veyan Sol in over 1.1, adding 1 run.", widePrompt));
        assertFalse(CommentaryService.isValid("SIX! Veyan Sol hits 6 runs off Orin Gale!", widePrompt));

        var byePrompt = new AiProvider.CommentaryPrompt(
                "1.2", 1, 2, "Orin Gale", "Veyan Sol", 2, 0, "BYE", 2, null, "bye, 2 runs");
        assertTrue(CommentaryService.isValid("Orin Gale to Veyan Sol in over 1.2, 2 runs via byes.", byePrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol wins the match off Orin Gale.", byePrompt));

        assertTrue(CommentaryGrammar.forDelivery(widePrompt).contains("wide"));
        assertTrue(CommentaryGrammar.forDelivery(byePrompt).contains("byes"));

        var sharedToken = new AiProvider.CommentaryPrompt(
                "4.1", 4, 1, "Kiran Malar", "Devi Kiran", 6, 6, "NONE", 0, null, "six runs, maximum");
        assertTrue(CommentaryService.isValid("SIX! Devi Kiran scores 6 runs off Kiran Malar in over 4.1!", sharedToken));
        assertFalse(CommentaryService.isValid("SIX! Devi Kiran Devi Kiran scores 6 runs off Kiran Malar in over 4.1!", sharedToken));

        var noBallBat = new AiProvider.CommentaryPrompt(
                "14.2", 14, 2, "Navi Karun", "Daya Roan", 2, 1, "NO_BALL", 0, null, "no ball, 2 runs");
        assertTrue(CommentaryService.isValid(
                "Navi Karun to Daya Roan in over 14.2, no-ball, 1 off the bat, 2 total runs (illegal delivery, free hit next).",
                noBallBat));
    }
}
