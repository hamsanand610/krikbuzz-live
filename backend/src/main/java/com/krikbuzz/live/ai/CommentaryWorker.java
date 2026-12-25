package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.CommittedDelivery;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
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
    private final ArrayBlockingQueue<Job> queue = new ArrayBlockingQueue<>(256);
    private volatile boolean running = true;
    private Thread worker;

    public CommentaryWorker(CommentaryRepository repo, CommentaryService service) {
        this.repo = repo;
        this.service = service;
    }

    @PostConstruct
    void start() {
        worker = Thread.ofVirtual().name("ai-commentary-worker").start(() -> {
            while (running) {
                try {
                    Job job = queue.poll(1, TimeUnit.SECONDS);
                    if (job != null) {
                        service.processJob(job.matchId(), job.seq(), job.attempts());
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
        repo.enqueue(event.matchId(), event.ball().seq());
        queue.offer(new Job(event.matchId(), event.ball().seq(), 0));
    }

    @Scheduled(fixedDelay = 4000, initialDelay = 2000)
    void recoverPending() {
        if (!running || !queue.isEmpty()) return;
        repo.backfillMissingDeliveries("demo", 12);
        for (var pending : repo.pending(8)) {
            if (!running) break;
            queue.offer(new Job(pending.matchId(), pending.seq(), pending.attempts()));
        }
    }

    public int queueDepth() {
        return queue.size();
    }
}
