package com.krikbuzz.live.scoring;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches")
class MatchController {
    record Feed(List<MatchLedger.Ball> balls) {}
    private final MatchLedger ledger;

    MatchController(MatchLedger ledger) { this.ledger = ledger; }

    @GetMapping
    List<MatchLedger.Match> matches() { return ledger.matches(); }

    @GetMapping("/{id}/balls")
    Feed balls(@PathVariable String id, @RequestParam long since) {
        if (since < 0 || id.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return new Feed(ledger.after(id, since));
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void unknown() {}
}
