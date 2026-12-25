package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.MatchLedger;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches/{id}/commentary")
class CommentaryController {
    record CommentaryItem(long seq, String text, String provider) {}
    record CommentaryList(List<CommentaryItem> commentary) {}

    private final CommentaryRepository repo;
    private final MatchLedger ledger;

    CommentaryController(CommentaryRepository repo, MatchLedger ledger) {
        this.repo = repo;
        this.ledger = ledger;
    }

    @GetMapping
    CommentaryList list(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        if (since < 0 || id.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        ledger.latestCycle(id);
        var items = repo.readyAfter(id, since).stream()
                .map(r -> new CommentaryItem(r.seq(), r.text(), r.provider()))
                .toList();
        return new CommentaryList(items);
    }

    @GetMapping("/status")
    CommentaryRepository.StatusCounts status(@PathVariable String id) {
        if (id.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        ledger.latestCycle(id);
        return repo.counts(id);
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void unknown() {}
}
