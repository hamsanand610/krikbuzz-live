package com.krikbuzz.live.predictions;

import com.krikbuzz.live.auth.Accounts;
import com.krikbuzz.live.scoring.MatchLedger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}")
class PredictionController {
    record CreatePrediction(@Min(1) @Max(2) int innings, @Min(1) @Max(50) int over, @NotBlank String bucket) {}
    record LeaderboardResponse(String matchId, int cycle, List<Predictions.LeaderboardEntry> leaderboard) {}
    record MyPredictionsResponse(String matchId, int cycle, List<Predictions.Prediction> predictions) {}

    private final Predictions predictions;
    private final MatchLedger ledger;

    PredictionController(Predictions predictions, MatchLedger ledger) {
        this.predictions = predictions;
        this.ledger = ledger;
    }

    @PostMapping("/predictions")
    ResponseEntity<?> create(@PathVariable String id,
                             @Valid @RequestBody CreatePrediction input,
                             @AuthenticationPrincipal Accounts.Identity identity) {
        if (id.length() > 100) return ResponseEntity.badRequest().body(Map.of("error", "invalid_match"));
        var saved = predictions.submit(id, identity.user().id(), input.innings(), input.over(), input.bucket().strip());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/predictions/mine")
    MyPredictionsResponse mine(@PathVariable String id, @AuthenticationPrincipal Accounts.Identity identity) {
        int cycle = ledger.latestCycle(id);
        return new MyPredictionsResponse(id, cycle, predictions.mine(id, identity.user().id(), cycle));
    }

    @GetMapping("/leaderboard")
    LeaderboardResponse leaderboard(@PathVariable String id) {
        int cycle = ledger.latestCycle(id);
        return new LeaderboardResponse(id, cycle, predictions.leaderboard(id, cycle));
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Map<String, String> unknown() { return Map.of("error", "unknown_match"); }

    @ExceptionHandler(Predictions.InvalidPrediction.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> invalid() { return Map.of("error", "invalid_prediction"); }

    @ExceptionHandler(Predictions.OverLocked.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Map<String, String> locked() { return Map.of("error", "over_locked"); }

    @ExceptionHandler(Predictions.AlreadyPredicted.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Map<String, String> duplicate() { return Map.of("error", "already_predicted"); }
}
