package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.CommittedDelivery;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CommentaryWorker {
    private record Job(String matchId, long seq, int attempts) {}

    private final CommentaryRepository repo;
    private final CommentaryService service;
    private final ArrayBlockingQueue<Job> queue = new ArrayBlockingQueue<>(512);
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
    private volatile boolean running = true;
    private Thread worker;

    public CommentaryWorker(CommentaryRepository repo, CommentaryService service) {
        this.repo = repo;
        this.service = service;
    }

    @PostConstruct
    void start() {
        worker = Thread.ofVirtual().name("ai-commentary-worker").start(() -> {
            try {
                service.auditAndRepair("demo", 250);
            } catch (Exception ignored) {
                // Non-fatal during test contexts without demo rows.
            }
            while (running) {
                try {
                    Job job = queue.poll(1, TimeUnit.SECONDS);
                    if (job != null) {
                        try {
                            service.processJob(job.matchId(), job.seq(), job.attempts());
                        } finally {
                            inFlight.remove(job.seq());
                        }
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception ignored) {
                    // Never crash the background commentary worker.
                }
            }
        });
    }

    @PreDestroy
    void stop() {
        running = false;
        if (worker != null) worker.interrupt();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDelivery(CommittedDelivery event) {
        long seq = event.ball().seq();
        repo.enqueue(event.matchId(), seq);
        if (inFlight.add(seq)) {
            if (!queue.offer(new Job(event.matchId(), seq, 0))) {
                inFlight.remove(seq);
            }
        }
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 2000)
    void recoverPending() {
        if (!running || queue.size() > 64) return;
        repo.backfillMissingDeliveries("demo", 24);
        for (var pending : repo.pending(16)) {
            if (!running) break;
            if (inFlight.add(pending.seq())) {
                if (!queue.offer(new Job(pending.matchId(), pending.seq(), pending.attempts()))) {
                    inFlight.remove(pending.seq());
                }
            }
        }
    }

    public int queueDepth() {
        return queue.size();
    }
}
