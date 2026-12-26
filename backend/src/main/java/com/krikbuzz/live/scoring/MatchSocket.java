package com.krikbuzz.live.scoring;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.adapter.NativeWebSocketSession;
import tools.jackson.databind.ObjectMapper;

@Component
public final class MatchSocket extends TextWebSocketHandler {
    private final Map<String, Fan> fans = new ConcurrentHashMap<>();
    private final Semaphore capacity = new Semaphore(64);
    private final MatchLedger ledger;
    private final ObjectMapper json;

    MatchSocket(MatchLedger ledger, ObjectMapper json) {
        this.ledger = ledger;
        this.json = json;
    }

    record Message(String type, String matchId, long seq, long recordedAt, MatchLedger.Ball ball,
                   List<Score.Frame> innings, Score.Result result) {}

    int active() { return fans.size(); }

    public void onRemoteDelivery(String matchId) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(matchId)) fan.wake.offer(true);
        }
    }

    public void onRemoteChat(String matchId, Object payload) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(matchId)) {
                if (!fan.chatQueue.offer(payload)) fan.overflow = true;
                fan.wake.offer(true);
            }
        }
    }

    public void onRemoteCommentary(CommittedCommentary event) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(event.matchId())) {
                if (!fan.chatQueue.offer(event)) fan.overflow = true;
                fan.wake.offer(true);
            }
        }
    }

    public void onRemoteSummary(CommittedSummary event) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(event.matchId())) {
                if (!fan.chatQueue.offer(event)) fan.overflow = true;
                fan.wake.offer(true);
            }
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        if (!capacity.tryAcquire()) {
            session.close(CloseStatus.SERVICE_OVERLOAD);
            return;
        }
        var fan = new Fan(session);
        fans.put(session.getId(), fan);
        Thread.startVirtualThread(fan);
    }

    @EventListener
    void committed(CommittedDelivery event) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(event.matchId())) fan.wake.offer(true);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void chatCommitted(CommittedChat event) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(event.matchId())) {
                if (!fan.chatQueue.offer(event.payload())) fan.overflow = true;
                fan.wake.offer(true);
            }
        }
    }

    @EventListener
    void commentaryCommitted(CommittedCommentary event) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(event.matchId())) {
                if (!fan.chatQueue.offer(event)) fan.overflow = true;
                fan.wake.offer(true);
            }
        }
    }

    @EventListener
    void summaryCommitted(CommittedSummary event) {
        for (var fan : fans.values()) {
            if (fan.sub.id().equals(event.matchId())) {
                if (!fan.chatQueue.offer(event)) fan.overflow = true;
                fan.wake.offer(true);
            }
        }
    }

    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
        var fan = fans.get(session.getId());
        if (fan != null) fan.lastPong = System.nanoTime();
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        session.close(CloseStatus.POLICY_VIOLATION);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable error) throws IOException {
        session.close(CloseStatus.SERVER_ERROR);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        var fan = fans.get(session.getId());
        if (fan != null) fan.wake.offer(true);
    }

    @PreDestroy
    void shutdown() {
        for (var fan : fans.values()) fan.close(CloseStatus.GOING_AWAY);
    }

    // One serial writer per fan. Only wakeups coalesce. PostgreSQL retains every ball.
    private final class Fan implements Runnable {
        final WebSocketSession session;
        final SocketConfiguration.Subscription sub;
        final ArrayBlockingQueue<Boolean> wake = new ArrayBlockingQueue<>(1);
        final ArrayBlockingQueue<Object> chatQueue = new ArrayBlockingQueue<>(50);
        volatile boolean overflow;
        volatile long lastPong = System.nanoTime();
        long lastPing = lastPong;
        long cursor;
        int cycle;
        Score score;
        boolean ready;

        Fan(WebSocketSession session) {
            this.session = session;
            sub = (SocketConfiguration.Subscription) session.getAttributes().get("subscription");
        }

        void close(CloseStatus status) {
            try {
                if (session.isOpen()) session.close(status);
            } catch (IOException ignored) {
                // The peer may already have disconnected.
            }
            wake.offer(true);
        }

        void send(Object value) throws IOException {
            session.sendMessage(new TextMessage(json.writeValueAsString(value)));
        }

        void markReady() throws IOException {
            if (!ready && cursor == sub.watermark()) {
                send(Map.of("type", "ready", "seq", cursor));
                ready = true;
            }
        }

        void advance(MatchLedger.StoredBall stored) throws IOException {
            var ball = stored.ball();
            if (ball.seq() != cursor + 1) throw new IllegalStateException("Delivery gap");
            if (cycle != ball.cycle()) {
                cycle = ball.cycle();
                score = ledger.newScore(sub.id(), cycle);
            }
            score.play(ball.outcome());
            if (ball.seq() > sub.since()) {
                send(new Message("ball", sub.id(), ball.seq(), stored.recordedAt(), ball,
                        score.innings(), score.result()));
            }
            cursor = ball.seq();
            markReady();
        }

        @Override
        public void run() {
            try {
                if (session instanceof NativeWebSocketSession nativeSocket) {
                    var connection = nativeSocket.getNativeSession(jakarta.websocket.Session.class);
                    if (connection != null) {
                        connection.getUserProperties().put("org.apache.tomcat.websocket.BLOCKING_SEND_TIMEOUT", 750L);
                        connection.setMaxIdleTimeout(60000);
                    }
                }
                cursor = ledger.cycleStart(sub.id(), sub.since());
                markReady();
                while (session.isOpen()) {
                    long now = System.nanoTime();
                    if (now - lastPong > TimeUnit.SECONDS.toNanos(45)) break;
                    if (now - lastPing > TimeUnit.SECONDS.toNanos(15)) {
                        session.sendMessage(new PingMessage());
                        lastPing = now;
                    }
                    var page = ledger.page(sub.id(), cursor);
                    for (var delivery : page) {
                        if (!session.isOpen()) return;
                        advance(delivery);
                    }
                    if (overflow) {
                        close(CloseStatus.SERVICE_OVERLOAD);
                        return;
                    }
                    if (ready && page.isEmpty()) {
                        Object chatMsg;
                        if (session.isOpen() && (chatMsg = chatQueue.poll()) != null) {
                            send(chatMsg);
                        }
                    }
                    if (page.isEmpty() && chatQueue.isEmpty()) wake.poll(2, TimeUnit.SECONDS);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException failure) {
                if (failure instanceof RuntimeException) {
                    System.getLogger(MatchSocket.class.getName()).log(System.Logger.Level.WARNING,
                            "Delivery stream failed: {0}", failure.getClass().getSimpleName());
                }
                close(CloseStatus.SERVER_ERROR);
            } finally {
                fans.remove(session.getId());
                capacity.release();
                close(CloseStatus.GOING_AWAY);
            }
        }
    }
}
