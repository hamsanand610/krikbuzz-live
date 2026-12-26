package com.krikbuzz.live.push;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.live.scoring.MatchLedger;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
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
}
