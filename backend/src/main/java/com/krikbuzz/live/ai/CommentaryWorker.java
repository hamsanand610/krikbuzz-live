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
    private final ArrayBlockingQueue<Job> liveQueue = new ArrayBlockingQueue<>(256);
    private final ArrayBlockingQueue<Job> repairQueue = new ArrayBlockingQueue<>(256);
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
    private volatile boolean running = true;
    private volatile long lastLiveAt = 0L;
    private volatile boolean liveBusy = false;
    private Thread liveWorker;
    private Thread repairWorker;

    public CommentaryWorker(CommentaryRepository repo, CommentaryService service) {
        this.repo = repo;
        this.service = service;
    }

    @PostConstruct
    void start() {
        liveWorker = Thread.ofVirtual().name("ai-live-worker").start(() -> {
            while (running) {
                try {
                    Job job = liveQueue.poll(1, TimeUnit.SECONDS);
                    if (job != null) {
                        liveBusy = true;
                        try {
                            service.processJob(job.matchId(), job.seq(), job.attempts());
                        } finally {
                            liveBusy = false;
                            inFlight.remove(job.seq());
                        }
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception ignored) {
                    // Never crash the live commentary worker.
                }
            }
        });

        repairWorker = Thread.ofVirtual().name("ai-repair-worker").start(() -> {
            try {
                service.auditAndRepair("demo", 500);
            } catch (Exception ignored) {
                // Non-fatal in test contexts without demo rows.
            }
            while (running) {
                try {
                    Job job = repairQueue.poll(1, TimeUnit.SECONDS);
                    if (job != null) {
                        while (running && (liveBusy || !liveQueue.isEmpty()
                                || System.currentTimeMillis() - lastLiveAt < 800)) {
                            Thread.sleep(100);
                        }
                        if (!running) break;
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
                    // Never crash the background repair worker.
                }
            }
        });
    }

    @PreDestroy
    void stop() {
        running = false;
        if (liveWorker != null) liveWorker.interrupt();
        if (repairWorker != null) repairWorker.interrupt();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDelivery(CommittedDelivery event) {
        lastLiveAt = System.currentTimeMillis();
        long seq = event.ball().seq();
        repo.enqueue(event.matchId(), seq);
        if (inFlight.add(seq)) {
            if (!liveQueue.offer(new Job(event.matchId(), seq, 0))) {
                inFlight.remove(seq);
            }
        }
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 2000)
    void scheduleRepair() {
        if (!running || repairQueue.size() > 32) return;
        repo.backfillMissingDeliveries("demo", 500);
        for (var pending : repo.pending(16)) {
            if (!running) break;
            if (inFlight.add(pending.seq())) {
                if (!repairQueue.offer(new Job(pending.matchId(), pending.seq(), pending.attempts()))) {
                    inFlight.remove(pending.seq());
                }
            }
        }
    }

    public int queueDepth() {
        return liveQueue.size();
    }
}
