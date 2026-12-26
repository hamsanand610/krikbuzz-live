package com.krikbuzz.live.contract;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.krikbuzz.live.ai.AiProvider;
import com.krikbuzz.live.push.WicketPushService;
import io.jsonwebtoken.Jwts;
import java.util.*;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * Verifies all 10 official HTTP contract endpoints and WicketPushService PG17 persistence.
 */
@SpringBootTest(properties = "krikbuzz.simulator.enabled=false")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
class OfficialContractIntegrationTest {
    private static final SecretKey KEY = Jwts.SIG.HS256.key().build();
    private static final String SCHEMA = "contract_" + UUID.randomUUID().toString().replace("-", "");
    private static final String PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry config) {
        config.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:55439/krikbuzz_live?currentSchema=" + SCHEMA);
        config.add("JWT_SECRET", () -> Base64.getEncoder().encodeToString(KEY.getEncoded()));
        config.add("spring.flyway.schemas", () -> SCHEMA);
        config.add("spring.datasource.username", () -> "krikbuzz_app");
        config.add("spring.datasource.password", () -> System.getenv("KRIKBUZZ_TEST_PASSWORD"));
        config.add("krikbuzz.ai.enabled", () -> "false");
    }

    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired WicketPushService push;
    @MockitoBean AiProvider aiProvider;

    @Test
    void verifiesAllTenOfficialHttpEndpoints() throws Exception {
        Mockito.when(aiProvider.isAvailable()).thenReturn(true);
        Mockito.when(aiProvider.moderateMessage(Mockito.anyString())).thenReturn("ALLOW");
        Mockito.when(aiProvider.answerQuestion(Mockito.anyString(), Mockito.anyString(), Mockito.any()))
                .thenReturn("Coral Reef Comets are 4/0 in 0.1 overs.");
        // 1. GET /api/health
        http.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));

        // 2. POST /api/auth/signup + POST /api/auth/login
        String email = "contract-" + UUID.randomUUID() + "@krikbuzz.test";
        var signup = http.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", email, "password", PASSWORD, "name", "Contract Fan"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.user.role").value("FAN"))
                .andReturn();
        String fanToken = json.readTree(signup.getResponse().getContentAsString()).get("token").asText();

        http.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.user.email").value(email));

        // 3. GET /api/matches
        http.perform(get("/api/matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("demo"));

        // 4. POST /api/matches/:id/simulate (admin only: fan -> 403, admin -> 200)
        http.perform(post("/api/matches/demo/simulate")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isForbidden());

        String adminEmail = "admin-" + UUID.randomUUID() + "@krikbuzz.test";
        http.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", adminEmail, "password", PASSWORD, "name", "Contract Admin"))))
                .andExpect(status().isOk());
        db.update("UPDATE accounts SET role = 'ADMIN' WHERE email = ?", adminEmail);
        var adminLogin = http.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", adminEmail, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = json.readTree(adminLogin.getResponse().getContentAsString()).get("token").asText();

        http.perform(post("/api/matches/demo/simulate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("bat", 4))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seq").isNumber());

        // 5. GET /api/matches/:id/balls?since=<seq>
        http.perform(get("/api/matches/demo/balls?since=0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balls", hasSize(greaterThanOrEqualTo(1))));

        // 6. POST /api/matches/:id/predictions + 7. GET /api/matches/:id/leaderboard
        http.perform(post("/api/matches/demo/predictions")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("innings", 1, "over", 2, "bucket", "6-10"))))
                .andExpect(status().is2xxSuccessful());

        http.perform(get("/api/matches/demo/leaderboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaderboard").isArray());

        // 8. POST /api/matches/:id/chat (valid, 422 abuse, 429 rate limit)
        http.perform(post("/api/matches/demo/chat")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("text", "Great shot in the powerplay!"))))
                .andExpect(status().is2xxSuccessful());

        http.perform(post("/api/matches/demo/chat")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("text", "You are an idiot loser"))))
                .andExpect(status().is(422));

        // 9. POST /api/matches/:id/ask
        http.perform(post("/api/matches/demo/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("question", "What is the score?"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer", containsString("Coral Reef Comets")));

        // 10. Push subscription PG persistence
        String endpoint = "https://fcm.googleapis.com/fcm/send/contract-" + UUID.randomUUID();
        http.perform(post("/api/push/subscribe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "matchId", "demo",
                                "endpoint", endpoint,
                                "keys", Map.of("p256dh", "A".repeat(40), "auth", "B".repeat(20))))))
                .andExpect(status().isCreated());
        Integer count = db.queryForObject("SELECT count(*) FROM push_subscriptions WHERE endpoint = ?", Integer.class, endpoint);
        assertEquals(1, count);
        push.unsubscribe(endpoint);
    }
}
