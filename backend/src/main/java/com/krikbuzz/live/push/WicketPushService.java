package com.krikbuzz.live.push;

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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * B1: Standards-based VAPID Web Push service for committed wicket alerts.
 * Validates push endpoints against trusted push providers (SSRF protection),
 * persists subscriptions in PostgreSQL, deduplicates by (match_id, cycle, seq),
 * and deletes expired (404/410) subscriptions automatically.
 */
@Service
public class WicketPushService {
    public record SubscriptionRow(UUID id, String endpoint, String p256dh, String auth, String matchId) {}
    public static class InvalidSubscription extends RuntimeException {}
    public static class RateLimited extends RuntimeException {}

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
    private final PushService pushClient;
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
            @Value("${VAPID_PUBLIC_KEY:}") String envPublic,
            @Value("${VAPID_PRIVATE_KEY:}") String envPrivate,
            @Value("${VAPID_SUBJECT:mailto:admin@krikbuzz.local}") String subject) {
        this.db = db;
        this.ledger = ledger;
        this.json = json;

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
        try {
            this.pushClient = new PushService(pub, priv, subject);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid VAPID configuration", e);
        }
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
        if (!allowRate(remoteAddr == null ? "unknown" : remoteAddr, System.nanoTime())) {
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
            int inserted = db.update("""
                    INSERT INTO wicket_push_log(match_id, cycle, seq, sent_at)
                    VALUES (?, ?, ?, now())
                    ON CONFLICT (match_id, cycle, seq) DO NOTHING
                    """, matchId, cycle, seq);
            if (inserted == 0) return;

            var subs = db.query("""
                    SELECT id, endpoint, p256dh, auth, match_id
                    FROM push_subscriptions
                    WHERE match_id = ?
                    """, (r, i) -> new SubscriptionRow(
                    UUID.fromString(r.getString(1)),
                    r.getString(2), r.getString(3), r.getString(4), r.getString(5)), matchId);
            if (subs.isEmpty()) return;

            var ctx = ledger.askContextForCycle(matchId, cycle);
            var ball = ctx.history().stream().filter(b -> b.seq() == seq).findFirst().orElse(null);
            if (ball == null || ball.dismissal() == null) return;
            var inn = ctx.innings().stream().filter(i -> i.innings() == ball.innings()).findFirst().orElse(null);
            String score = inn == null ? "" : (inn.teamName() + " " + inn.runs() + "/" + inn.wickets());
            String payload = json.writeValueAsString(Map.of(
                    "title", "WICKET! " + ball.strikerName() + " (" + ball.dismissal().toLowerCase(Locale.ROOT) + ")",
                    "body", "b " + ball.bowlerName() + " · Over " + ball.overLabel() + (score.isEmpty() ? "" : " · " + score),
                    "url", "/?match=" + matchId + "&seq=" + seq,
                    "tag", "wicket-" + matchId + "-" + cycle + "-" + seq
            ));
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);

            for (var sub : subs) {
                try {
                    var res = pushClient.send(new Notification(sub.endpoint(), sub.p256dh(), sub.auth(), bytes));
                    int code = res.getStatusLine().getStatusCode();
                    if (code == 404 || code == 410) {
                        db.update("DELETE FROM push_subscriptions WHERE id = ?", sub.id());
                    }
                } catch (Exception ignored) {
                    // Never allow one failed push endpoint to affect other subscribers or scoring.
                }
            }
        } catch (Exception ignored) {
            // Non-blocking background delivery.
        }
    }
}
