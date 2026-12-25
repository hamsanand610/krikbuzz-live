package com.krikbuzz.live.scoring;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class SimulationController {
    private final MatchLedger ledger;
    private final ApplicationEventPublisher events;

    SimulationController(MatchLedger ledger, ApplicationEventPublisher events) {
        this.ledger = ledger;
        this.events = events;
    }

    @PostMapping("/api/matches/{id}/simulate")
    ResponseEntity<?> simulate(@PathVariable String id) {
        if (!"demo".equals(id)) return ResponseEntity.status(404).body(Map.of("error", "unknown_match"));
        var delivery = ledger.simulateDue(ThreadLocalRandom.current());
        if (delivery == null) return ResponseEntity.noContent().build();
        events.publishEvent(delivery);
        return ResponseEntity.ok(delivery.ball());
    }
}
