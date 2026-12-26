package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.MatchLedger;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}/summaries")
class InningsSummaryController {
    record SummaryList(List<InningsSummaryService.SummaryDto> summaries) {}

    private final InningsSummaryService service;

    InningsSummaryController(InningsSummaryService service) {
        this.service = service;
    }

    @GetMapping
    SummaryList list(@PathVariable String id, @RequestParam(required = false) Integer cycle) {
        return new SummaryList(service.listForMatch(id, cycle));
    }

    @GetMapping("/{innings}")
    InningsSummaryService.SummaryDto single(
            @PathVariable String id,
            @PathVariable int innings,
            @RequestParam(required = false) Integer cycle) {
        var list = service.listForMatch(id, cycle);
        return list.stream()
                .filter(s -> s.innings() == innings)
                .findFirst()
                .orElseThrow(MatchLedger.UnknownMatch::new);
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Map<String, String> unknown() { return Map.of("error", "summary_not_found"); }
}
