package com.krikbuzz.live.ai;

import com.krikbuzz.live.scoring.CommittedDelivery;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CommentaryWorker {
    private record Job(String matchId, long seq, int attempts, long enqueuedAt) {}

    private final CommentaryRepository repo;
    private final CommentaryService service;
    private final ArrayBlockingQueue<Job> liveQueue = new ArrayBlockingQueue<>(256);
    private final ArrayBlockingQueue<Job> repairQueue = new ArrayBlockingQueue<>(256);
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
    private final Semaphore llamaSlot = new Semaphore(1, true);
    private final AtomicLong lastQueueWaitMs = new AtomicLong();
    private final AtomicLong lastInferenceMs = new AtomicLong();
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
                        long startInfer = System.currentTimeMillis();
                        lastQueueWaitMs.set(Math.max(0, startInfer - job.enqueuedAt()));
                        llamaSlot.acquire();
                        try {
                            service.processJob(job.matchId(), job.seq(), job.attempts());
                        } finally {
                            llamaSlot.release();
                            lastInferenceMs.set(System.currentTimeMillis() - startInfer);
                            liveBusy = false;
                            inFlight.remove(job.seq());
                        }
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception ignored) {
                    liveBusy = false;
                }
            }
        });

        repairWorker = Thread.ofVirtual().name("ai-repair-worker").start(() -> {
            try {
                service.auditAndRepair("demo", 200);
            } catch (Exception ignored) {
                // Non-fatal in test contexts without demo rows.
            }
            while (running) {
                try {
                    Job job = repairQueue.poll(1, TimeUnit.SECONDS);
                    if (job != null) {
                        // Pause historical repair whenever live commentary is active or recent (< 1.5s).
                        while (running && (liveBusy || !liveQueue.isEmpty()
                                || System.currentTimeMillis() - lastLiveAt < 1500
                                || lastInferenceMs.get() > 1400)) {
                            Thread.sleep(200);
                        }
                        if (!running) break;
                        if (!llamaSlot.tryAcquire(200, TimeUnit.MILLISECONDS)) {
                            inFlight.remove(job.seq());
                            continue;
                        }
                        try {
                            if (!liveQueue.isEmpty()) {
                                inFlight.remove(job.seq());
                                continue;
                            }
                            service.processJob(job.matchId(), job.seq(), job.attempts());
                        } finally {
                            llamaSlot.release();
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

    @EventListener
    public void onDelivery(CommittedDelivery event) {
        long now = System.currentTimeMillis();
        lastLiveAt = now;
        long seq = event.ball().seq();
        repo.enqueue(event.matchId(), seq);
        if (inFlight.add(seq)) {
            if (!liveQueue.offer(new Job(event.matchId(), seq, 0, now))) {
                inFlight.remove(seq);
            }
        }
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 2000)
    void scheduleRepair() {
        if (!running || !liveQueue.isEmpty() || repairQueue.size() > 16) return;
        repo.backfillMissingDeliveries("demo", 200);
        for (var pending : repo.pending(8)) {
            if (!running || !liveQueue.isEmpty()) break;
            if (inFlight.add(pending.seq())) {
                if (!repairQueue.offer(new Job(pending.matchId(), pending.seq(), pending.attempts(),
                        System.currentTimeMillis()))) {
                    inFlight.remove(pending.seq());
                }
            }
        }
    }

    public int queueDepth() {
        return liveQueue.size();
    }

    public long lastQueueWaitMs() {
        return lastQueueWaitMs.get();
    }

    public long lastInferenceMs() {
        return lastInferenceMs.get();
    }
}
