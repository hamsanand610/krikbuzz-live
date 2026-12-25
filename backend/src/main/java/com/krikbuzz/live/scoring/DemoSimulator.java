package com.krikbuzz.live.scoring;

import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "krikbuzz.simulator.enabled", matchIfMissing = true)
class DemoSimulator {
    private final MatchLedger ledger;
    private final ApplicationEventPublisher events;

    DemoSimulator(MatchLedger ledger, ApplicationEventPublisher events) {
        this.ledger = ledger;
        this.events = events;
    }

    // Poll the durable deadline. The transactional proxy returns only after commit.
    @Scheduled(fixedRate = 100)
    void tick() {
        var delivery = ledger.simulateDue(ThreadLocalRandom.current());
        if (delivery != null) events.publishEvent(delivery);
    }
}
