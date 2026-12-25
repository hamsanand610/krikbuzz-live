package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.MatchLedger;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}/ask")
class AskController {
    record AskRequest(@NotBlank @Size(max = 300) String question) {}
    record AskResponse(String answer) {}

    private final AskService askService;

    AskController(AskService askService) {
        this.askService = askService;
    }

    @PostMapping
    AskResponse ask(@PathVariable String id,
                    @Valid @RequestBody AskRequest input,
                    HttpServletRequest request) {
        var result = askService.ask(id, input.question(), request.getRemoteAddr());
        return new AskResponse(result.answer());
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Map<String, String> unknown() { return Map.of("error", "unknown_match"); }

    @ExceptionHandler(AskService.InvalidQuestion.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> invalid() { return Map.of("error", "invalid_question"); }

    @ExceptionHandler(AskService.RateLimited.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    Map<String, String> rateLimited() { return Map.of("error", "rate_limited"); }
}
