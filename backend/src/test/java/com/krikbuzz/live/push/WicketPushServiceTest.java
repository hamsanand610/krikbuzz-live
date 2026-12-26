package com.krikbuzz.live.push;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;

import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.MatchLedger;
import com.krikbuzz.live.scoring.Outcome;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

class WicketPushServiceTest {
    @Test
    void rejectsUntrustedAndInternalEndpointsSsrf() {
        assertTrue(WicketPushService.isTrustedPushEndpoint("https://fcm.googleapis.com/fcm/send/abc123"));
        assertTrue(WicketPushService.isTrustedPushEndpoint("https://updates.push.services.mozilla.com/wpush/v2/xyz"));
        assertTrue(WicketPushService.isTrustedPushEndpoint("https://web.push.apple.com/QAbc"));
        assertTrue(WicketPushService.isTrustedPushEndpoint("https://wns2-bn2p.notify.windows.com/w/?token=abc"));

        assertFalse(WicketPushService.isTrustedPushEndpoint("http://fcm.googleapis.com/fcm/send/abc"));
        assertFalse(WicketPushService.isTrustedPushEndpoint("http://127.0.0.1:8080/internal"));
        assertFalse(WicketPushService.isTrustedPushEndpoint("https://169.254.169.254/latest/meta-data/"));
        assertFalse(WicketPushService.isTrustedPushEndpoint("https://evil.example/push"));
        assertFalse(WicketPushService.isTrustedPushEndpoint("https://user:pass@fcm.googleapis.com/send"));
    }

    @Test
    void generatesVapidKeyAndEnforcesRateAndKeyValidation() {
        var db = Mockito.mock(JdbcTemplate.class);
        var ledger = Mockito.mock(MatchLedger.class);
        var svc = new WicketPushService(db, ledger, new ObjectMapper(), "", "", "mailto:test@krikbuzz.local");
        assertNotNull(svc.publicKey());
        assertTrue(svc.publicKey().length() >= 80);

        assertThrows(WicketPushService.InvalidSubscription.class,
                () -> svc.subscribe("demo", "https://evil.example/push", "A".repeat(40), "B".repeat(20), "1.2.3.4"));
        assertThrows(WicketPushService.InvalidSubscription.class,
                () -> svc.subscribe("demo", "https://fcm.googleapis.com/fcm/send/x", "short", "B".repeat(20), "1.2.3.4"));

        svc.subscribe("demo", "https://fcm.googleapis.com/fcm/send/x", "A".repeat(40), "B".repeat(20), "1.2.3.4");
        Mockito.verify(db).update(Mockito.contains("INSERT INTO push_subscriptions"),
                Mockito.any(), Mockito.eq("https://fcm.googleapis.com/fcm/send/x"),
                Mockito.eq("A".repeat(40)), Mockito.eq("B".repeat(20)), Mockito.eq("demo"));

        svc.unsubscribe("https://fcm.googleapis.com/fcm/send/x");
        Mockito.verify(db).update(Mockito.contains("DELETE FROM push_subscriptions"),
                Mockito.eq("https://fcm.googleapis.com/fcm/send/x"));
    }

    @Test
    void ignoresNonWicketDeliveries() {
        var db = Mockito.mock(JdbcTemplate.class);
        var ledger = Mockito.mock(MatchLedger.class);
        var svc = new WicketPushService(db, ledger, new ObjectMapper(), "pub", (sub, p) -> 201);
        var ball = new MatchLedger.Ball(10L, 1, 1, "p1", "p2", "b1",
                new Outcome(4, Outcome.Extra.NONE, 0, null), 4, true);
        svc.onDelivery(new CommittedDelivery("demo", ball));
        Mockito.verifyNoInteractions(db, ledger);
    }

    @Test
    @SuppressWarnings("unchecked")
    void buildsAccurateWicketPayloadAndHandlesAcceptedRetryAndExpired() throws Exception {
        var db = Mockito.mock(JdbcTemplate.class);
        var ledger = Mockito.mock(MatchLedger.class);
        var mapper = new ObjectMapper();

        var ballFact = new MatchLedger.BallSummary(42L, 1, "2.4", "Rohan Iyer", "Aarav Mehta",
                0, 0, "NONE", "CAUGHT");
        var innFact = new MatchLedger.InningsDetail(1, "Coral Reef Comets",
                24, 2, 16, "2.4", 104, null, null, null, null,
                "Aarav Mehta", "Veyan Sol", "Rohan Iyer", false);
        var ctx = new MatchLedger.AskContext("demo", 1, 20, null, List.of(innFact),
                List.of(), List.of(ballFact));
        Mockito.when(ledger.askContextForCycle("demo", 1)).thenReturn(ctx);

        var subOk = new WicketPushService.SubscriptionRow(UUID.randomUUID(),
                "https://fcm.googleapis.com/fcm/send/ok", "A".repeat(40), "B".repeat(20), "demo");
        var subRetry = new WicketPushService.SubscriptionRow(UUID.randomUUID(),
                "https://fcm.googleapis.com/fcm/send/retry", "A".repeat(40), "B".repeat(20), "demo");
        var subGone = new WicketPushService.SubscriptionRow(UUID.randomUUID(),
                "https://fcm.googleapis.com/fcm/send/gone", "A".repeat(40), "B".repeat(20), "demo");

        Mockito.when(db.query(Mockito.contains("FROM push_subscriptions"), Mockito.any(RowMapper.class), Mockito.eq("demo")))
                .thenReturn(List.of(subOk, subRetry, subGone));
        Mockito.when(db.update(Mockito.contains("INSERT INTO wicket_push_deliveries"),
                Mockito.eq("demo"), Mockito.eq(1), Mockito.eq(42L), Mockito.any())).thenReturn(1);

        List<String> payloads = new ArrayList<>();
        WicketPushService.PushTransport transport = (sub, bytes) -> {
            payloads.add(new String(bytes, StandardCharsets.UTF_8));
            if (sub.endpoint().endsWith("/ok")) return 201;
            if (sub.endpoint().endsWith("/retry")) return 503;
            return 410;
        };

        var svc = new WicketPushService(db, ledger, mapper, "pub", transport);
        svc.dispatchWicket("demo", 1, 42L);

        assertEquals(3, payloads.size());
        var parsed = mapper.readTree(payloads.getFirst());
        assertEquals("WICKET! Aarav Mehta (caught)", parsed.get("title").asText());
        assertEquals("b Rohan Iyer · Over 2.4 · Coral Reef Comets 24/2", parsed.get("body").asText());

        Mockito.verify(db).update(Mockito.contains("SET status = 'ACCEPTED'"),
                Mockito.eq(1), Mockito.eq(201), Mockito.eq("demo"), Mockito.eq(1), Mockito.eq(42L), Mockito.eq(subOk.id()));
        Mockito.verify(db).update(Mockito.contains("SET status = 'RETRY_PENDING'"),
                Mockito.eq(1), Mockito.eq(503), Mockito.eq("http_503"), Mockito.eq(5L),
                Mockito.eq("demo"), Mockito.eq(1), Mockito.eq(42L), Mockito.eq(subRetry.id()));
        Mockito.verify(db).update(Mockito.contains("DELETE FROM push_subscriptions WHERE id = ?"), Mockito.eq(subGone.id()));
    }
}
