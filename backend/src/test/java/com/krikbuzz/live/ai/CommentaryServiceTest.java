package com.krikbuzz.live.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommentaryServiceTest {
    @Test
    void acceptsGroundedCommentaryAndRejectsHallucinations() {
        var sixPrompt = new AiProvider.CommentaryPrompt(
                "3.4", 3, 4, "Orin Gale", "Veyan Sol", 6, 6, "NONE", 0, null, "six runs, maximum");
        assertTrue(CommentaryService.isValid("Veyan Sol launches Orin Gale for six runs!", sixPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol hits 50 runs!", sixPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol is bowled out!", sixPrompt));
        assertFalse(CommentaryService.isValid("Someone hits a boundary.", sixPrompt));

        var dotPrompt = new AiProvider.CommentaryPrompt(
                "1.1", 1, 1, "Orin Gale", "Veyan Sol", 0, 0, "NONE", 0, null, "dot ball, 0 runs");
        assertTrue(CommentaryService.isValid("Dot ball from Orin Gale to Veyan Sol.", dotPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol hits a four off Orin Gale.", dotPrompt));

        var outPrompt = new AiProvider.CommentaryPrompt(
                "4.2", 4, 2, "Orin Gale", "Veyan Sol", 0, 0, "NONE", 0, "BOWLED", "OUT (bowled, wicket)");
        assertTrue(CommentaryService.isValid("Orin Gale bowls Veyan Sol! Big wicket.", outPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol hits a six off Orin Gale.", outPrompt));
        assertFalse(CommentaryService.isValid("Orin Gale bowls Veyan Sol, winning the match.", outPrompt));
        assertFalse(CommentaryService.isValid("Veyan Sol caught behind off Orin Gale.", outPrompt));
    }
}
