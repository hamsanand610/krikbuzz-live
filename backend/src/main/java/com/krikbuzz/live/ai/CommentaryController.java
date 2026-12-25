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
    record CommentaryStatus(long totalDeliveries, long ready, long pending, long failed, long missing,
                            int liveQueueDepth, long lastQueueWaitMs, long lastInferenceMs) {}

    private final CommentaryRepository repo;
    private final CommentaryWorker worker;
    private final MatchLedger ledger;

    CommentaryController(CommentaryRepository repo, CommentaryWorker worker, MatchLedger ledger) {
        this.repo = repo;
        this.worker = worker;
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
    CommentaryStatus status(@PathVariable String id) {
        if (id.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        ledger.latestCycle(id);
        var c = repo.counts(id);
        return new CommentaryStatus(c.totalDeliveries(), c.ready(), c.pending(), c.failed(), c.missing(),
                worker.queueDepth(), worker.lastQueueWaitMs(), worker.lastInferenceMs());
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void unknown() {}
}
