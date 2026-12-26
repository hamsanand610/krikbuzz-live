package com.krikbuzz.live.push;

import com.krikbuzz.live.realtime.DistributedRateLimiter;
import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.MatchLedger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * B1: Standards-based VAPID Web Push service for committed wicket alerts.
 * Validates push endpoints against trusted push providers (SSRF protection),
 * persists subscriptions in PostgreSQL, tracks per-subscriber provider acceptance
 * and bounded retries in wicket_push_deliveries (distinct from OS device display),
 * and deletes expired (404/410) subscriptions automatically.
 */
@Service
public class WicketPushService {
    @FunctionalInterface
    interface PushTransport {
        int send(SubscriptionRow sub, byte[] payload) throws Exception;
    }

    public record SubscriptionRow(UUID id, String endpoint, String p256dh, String auth, String matchId) {}
    public static class InvalidSubscription extends RuntimeException {}
    public static class RateLimited extends RuntimeException {}

    private static final int MAX_ATTEMPTS = 3;
    private static final List<String> TRUSTED_PUSH_HOSTS = List.of(
            "fcm.googleapis.com",
            "updates.push.services.mozilla.com",
            "push.services.mozilla.com",
            ".push.apple.com",
            ".notify.windows.com"
    );

    private final JdbcTemplate db;
    private final MatchLedger ledger;
    private final ObjectMapper json;
    private final String publicKey;
    private final PushTransport transport;
    private final DistributedRateLimiter distributedRateLimiter;
    private final Map<String, Deque<Long>> rateWindows = new ConcurrentHashMap<>();

    static {
        if (Security.getProvider("BC") == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    public WicketPushService(
            JdbcTemplate db,
            MatchLedger ledger,
            ObjectMapper json,
            String envPublic,
            String envPrivate,
            String subject) {
        this(db, ledger, json, envPublic, envPrivate, subject, null);
    }

    @Autowired
    public WicketPushService(
            JdbcTemplate db,
            MatchLedger ledger,
            ObjectMapper json,
            @Value("${VAPID_PUBLIC_KEY:}") String envPublic,
            @Value("${VAPID_PRIVATE_KEY:}") String envPrivate,
            @Value("${VAPID_SUBJECT:mailto:admin@krikbuzz.local}") String subject,
            @Nullable DistributedRateLimiter distributedRateLimiter) {
        this.db = db;
        this.ledger = ledger;
        this.json = json;
        this.distributedRateLimiter = distributedRateLimiter;

        String pub = envPublic == null ? "" : envPublic.strip();
        String priv = envPrivate == null ? "" : envPrivate.strip();
        if (pub.isBlank() || priv.isBlank()) {
            try {
                KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC", "BC");
                kpg.initialize(new ECGenParameterSpec("secp256r1"));
                KeyPair kp = kpg.generateKeyPair();
                pub = Base64.getUrlEncoder().withoutPadding().encodeToString(
                        Utils.encode((org.bouncycastle.jce.interfaces.ECPublicKey) kp.getPublic()));
                priv = Base64.getUrlEncoder().withoutPadding().encodeToString(
                        Utils.encode((org.bouncycastle.jce.interfaces.ECPrivateKey) kp.getPrivate()));
            } catch (Exception e) {
                throw new IllegalStateException("Failed to initialize VAPID keypair", e);
            }
        }
        this.publicKey = pub;
        PushService client;
        try {
            client = new PushService(pub, priv, subject);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid VAPID configuration", e);
        }
        this.transport = (sub, bytes) -> client.send(
                new Notification(sub.endpoint(), sub.p256dh(), sub.auth(), bytes)).getStatusLine().getStatusCode();
    }

    WicketPushService(JdbcTemplate db, MatchLedger ledger, ObjectMapper json, String publicKey, PushTransport transport) {
        this.db = db;
        this.ledger = ledger;
        this.json = json;
        this.publicKey = publicKey;
        this.transport = transport;
        this.distributedRateLimiter = null;
    }

    public String publicKey() {
        return publicKey;
    }

    public static boolean isTrustedPushEndpoint(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 1024) return false;
        try {
            URI uri = URI.create(raw.strip());
            if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
            if (uri.getUserInfo() != null) return false;
            String host = uri.getHost();
            if (host == null) return false;
            String h = host.toLowerCase(Locale.ROOT);
            for (String allowed : TRUSTED_PUSH_HOSTS) {
                if (allowed.startsWith(".")) {
                    if (h.endsWith(allowed) && h.length() > allowed.length()) return true;
                } else if (h.equals(allowed)) {
                    return true;
                }
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean allowRate(String remoteAddr, long nowNanos) {
        if (rateWindows.size() > 4096 && !rateWindows.containsKey(remoteAddr)) rateWindows.clear();
        Deque<Long> q = rateWindows.computeIfAbsent(remoteAddr, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && nowNanos - q.peekFirst() >= 60_000_000_000L) q.pollFirst();
            if (q.size() >= 20) return false;
            q.addLast(nowNanos);
            return true;
        }
    }

    public void subscribe(String matchId, String endpoint, String p256dh, String auth, String remoteAddr) {
        String addr = remoteAddr == null ? "unknown" : remoteAddr;
        Boolean dist = distributedRateLimiter == null ? null : distributedRateLimiter.tryAcquire("push", addr, 20, 60);
        if (dist != null ? !dist : !allowRate(addr, System.nanoTime())) {
            throw new RateLimited();
        }
        if (!isTrustedPushEndpoint(endpoint)
                || p256dh == null || !p256dh.matches("[A-Za-z0-9_-]{20,200}")
                || auth == null || !auth.matches("[A-Za-z0-9_-]{12,64}")) {
            throw new InvalidSubscription();
        }
        String targetMatch = (matchId == null || matchId.isBlank()) ? "demo" : matchId.strip();
        db.update("""
                INSERT INTO push_subscriptions(id, endpoint, p256dh, auth, match_id, created_at)
                VALUES (?, ?, ?, ?, ?, now())
                ON CONFLICT (endpoint) DO UPDATE SET
                    p256dh = EXCLUDED.p256dh,
                    auth = EXCLUDED.auth,
                    match_id = EXCLUDED.match_id
                """, UUID.randomUUID(), endpoint.strip(), p256dh, auth, targetMatch);
    }

    public void unsubscribe(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) return;
        db.update("DELETE FROM push_subscriptions WHERE endpoint = ?", endpoint.strip());
    }

    @EventListener
    public void onDelivery(CommittedDelivery event) {
        if (event.ball().outcome().dismissal() == null) return;
        String matchId = event.matchId();
        int cycle = event.ball().cycle();
        long seq = event.ball().seq();
        Thread.ofVirtual().name("wicket-push-" + seq).start(() -> dispatchWicket(matchId, cycle, seq));
    }

    void dispatchWicket(String matchId, int cycle, long seq) {
        try {
            byte[] bytes = buildWicketPayload(matchId, cycle, seq);
            if (bytes == null) return;

            var subs = db.query("""
                    SELECT id, endpoint, p256dh, auth, match_id
                    FROM push_subscriptions
                    WHERE match_id = ?
                    """, (r, i) -> new SubscriptionRow(
                    UUID.fromString(r.getString(1)),
                    r.getString(2), r.getString(3), r.getString(4), r.getString(5)), matchId);
            if (subs.isEmpty()) return;

            for (var sub : subs) {
                int created = db.update("""
                        INSERT INTO wicket_push_deliveries(match_id, cycle, seq, subscription_id, status, attempts, next_retry_at, updated_at)
                        VALUES (?, ?, ?, ?, 'PENDING', 0, now(), now())
                        ON CONFLICT (match_id, cycle, seq, subscription_id) DO NOTHING
                        """, matchId, cycle, seq, sub.id());
                if (created == 0) continue;
                deliverAttempt(matchId, cycle, seq, sub, 0, bytes);
            }
        } catch (Exception ignored) {
            // Non-blocking background delivery.
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void retryPendingDeliveries() {
        var due = db.query("""
                WITH claimed AS (
                    SELECT match_id, cycle, seq, subscription_id
                    FROM wicket_push_deliveries
                    WHERE status = 'RETRY_PENDING' AND next_retry_at <= now()
                    ORDER BY next_retry_at ASC
                    LIMIT 20
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE wicket_push_deliveries d
                SET next_retry_at = now() + interval '20 seconds', updated_at = now()
                FROM claimed c
                JOIN push_subscriptions s ON s.id = c.subscription_id
                WHERE d.match_id = c.match_id AND d.cycle = c.cycle
                  AND d.seq = c.seq AND d.subscription_id = c.subscription_id
                RETURNING d.match_id, d.cycle, d.seq, d.attempts,
                          s.id, s.endpoint, s.p256dh, s.auth, s.match_id
                """, (r, i) -> new PendingDelivery(
                r.getString(1), r.getInt(2), r.getLong(3), r.getInt(4),
                new SubscriptionRow(UUID.fromString(r.getString(5)), r.getString(6), r.getString(7), r.getString(8), r.getString(9))));
        for (var item : due) {
            byte[] bytes = buildWicketPayload(item.matchId(), item.cycle(), item.seq());
            if (bytes == null) {
                db.update("UPDATE wicket_push_deliveries SET status = 'FAILED', last_error = 'missing_wicket', updated_at = now() WHERE match_id = ? AND cycle = ? AND seq = ? AND subscription_id = ?",
                        item.matchId(), item.cycle(), item.seq(), item.sub().id());
                continue;
            }
            deliverAttempt(item.matchId(), item.cycle(), item.seq(), item.sub(), item.attempts(), bytes);
        }
    }

    private record PendingDelivery(String matchId, int cycle, long seq, int attempts, SubscriptionRow sub) {}

    byte[] buildWicketPayload(String matchId, int cycle, long seq) {
        try {
            var ctx = ledger.askContextForCycle(matchId, cycle);
            var ball = ctx.history().stream().filter(b -> b.seq() == seq).findFirst().orElse(null);
            if (ball == null || ball.dismissal() == null) return null;
            var inn = ctx.innings().stream().filter(i -> i.innings() == ball.innings()).findFirst().orElse(null);
            String score = inn == null ? "" : (inn.teamName() + " " + inn.runs() + "/" + inn.wickets());
            String payload = json.writeValueAsString(Map.of(
                    "title", "WICKET! " + ball.strikerName() + " (" + ball.dismissal().toLowerCase(Locale.ROOT) + ")",
                    "body", "b " + ball.bowlerName() + " · Over " + ball.overLabel() + (score.isEmpty() ? "" : " · " + score),
                    "url", "/?match=" + matchId + "&seq=" + seq,
                    "tag", "wicket-" + matchId + "-" + cycle + "-" + seq
            ));
            return payload.getBytes(StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void deliverAttempt(String matchId, int cycle, long seq, SubscriptionRow sub, int priorAttempts, byte[] bytes) {
        int nextAttempt = priorAttempts + 1;
        try {
            int code = transport.send(sub, bytes);
            if (code >= 200 && code < 300) {
                db.update("""
                        UPDATE wicket_push_deliveries
                        SET status = 'ACCEPTED', attempts = ?, http_status = ?, last_error = NULL,
                            accepted_at = now(), updated_at = now()
                        WHERE match_id = ? AND cycle = ? AND seq = ? AND subscription_id = ?
                        """, nextAttempt, code, matchId, cycle, seq, sub.id());
                db.update("""
                        INSERT INTO wicket_push_log(match_id, cycle, seq, sent_at)
                        VALUES (?, ?, ?, now())
                        ON CONFLICT (match_id, cycle, seq) DO NOTHING
                        """, matchId, cycle, seq);
            } else if (code == 404 || code == 410) {
                db.update("DELETE FROM push_subscriptions WHERE id = ?", sub.id());
            } else {
                markRetryOrFailed(matchId, cycle, seq, sub.id(), nextAttempt, code, "http_" + code);
            }
        } catch (Exception ex) {
            markRetryOrFailed(matchId, cycle, seq, sub.id(), nextAttempt, null,
                    ex.getClass().getSimpleName());
        }
    }

    private void markRetryOrFailed(String matchId, int cycle, long seq, UUID subId, int attempts, Integer code, String err) {
        if (attempts < MAX_ATTEMPTS) {
            long delaySec = attempts * 5L;
            db.update("""
                    UPDATE wicket_push_deliveries
                    SET status = 'RETRY_PENDING', attempts = ?, http_status = ?, last_error = ?,
                        next_retry_at = now() + (? * interval '1 second'), updated_at = now()
                    WHERE match_id = ? AND cycle = ? AND seq = ? AND subscription_id = ?
                    """, attempts, code, err, delaySec, matchId, cycle, seq, subId);
        } else {
            db.update("""
                    UPDATE wicket_push_deliveries
                    SET status = 'FAILED', attempts = ?, http_status = ?, last_error = ?, updated_at = now()
                    WHERE match_id = ? AND cycle = ? AND seq = ? AND subscription_id = ?
                    """, attempts, code, err, matchId, cycle, seq, subId);
        }
    }
}
