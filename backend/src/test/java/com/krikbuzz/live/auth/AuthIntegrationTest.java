package com.krikbuzz.live.auth;

import io.jsonwebtoken.Jwts;
import java.util.*;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "krikbuzz.simulator.enabled=false")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "KRIKBUZZ_TEST_PG", matches = "true")
class AuthIntegrationTest {
    private static final SecretKey KEY = Jwts.SIG.HS256.key().build();
    private static final String SCHEMA = "auth_" + UUID.randomUUID().toString().replace("-", "");
    private static final String PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry config) {
        config.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:55439/krikbuzz_live?currentSchema=" + SCHEMA);
        config.add("JWT_SECRET", () -> Base64.getEncoder().encodeToString(KEY.getEncoded()));
        config.add("spring.flyway.schemas", () -> SCHEMA);
        config.add("spring.datasource.username", () -> "krikbuzz_app");
        config.add("spring.datasource.password", () -> System.getenv("KRIKBUZZ_TEST_PASSWORD"));
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;

    private String call(String action, String email, String password, int status, String role) throws Exception {
        var body = new HashMap<>(Map.of("email", email, "password", password));
        if (action.equals("signup")) body.put("name", "Test Fan");
        var result = mvc.perform(post("/api/auth/" + action).contentType("application/json")
                .with(r -> { r.setRemoteAddr(email.startsWith("limit") ? "127.0.0.2" : "127.0.0.1"); return r; })
                .content(json.writeValueAsString(body))).andExpect(status().is(status))
                .andReturn().getResponse().getContentAsString();
        if (status != 200) return result;
        var data = json.readTree(result);
        assertEquals(2, data.size());
        assertEquals(4, data.get("user").size());
        assertEquals(role, data.get("user").get("role").asString());
        assertFalse(result.contains(password));
        return data.get("token").asString();
    }

    private void protectedPost(String path, String token, int expected) throws Exception {
        mvc.perform(post(path).header("Authorization", "Bearer " + token)).andExpect(status().is(expected));
    }

    @Test
    void credentialsRolesExpiryAndLogout() throws Exception {
        String email = "fan@example.org";
        String fan = call("signup", email, PASSWORD, 200, "FAN");
        assertTrue(db.queryForObject("SELECT password_hash FROM accounts", String.class).startsWith("$2"));
        call("signup", "FAN@example.org", PASSWORD, 409, null);
        assertEquals(call("login", email, "incorrect", 401, null),
                call("login", "unknown@example.org", "incorrect", 401, null));
        String login = call("login", email, PASSWORD, 200, "FAN");
        String simulate = "/api/matches/demo/simulate";
        String logout = "/api/auth/logout";
        protectedPost(simulate, fan, 403);
        protectedPost(logout, login + "broken", 401);
        var claims = Jwts.parser().verifyWith(KEY).build().parseSignedClaims(login).getPayload();
        String expired = Jwts.builder().claims(claims).expiration(new Date(System.currentTimeMillis()-60000))
                .signWith(KEY).compact();
        protectedPost(logout, expired, 401);
        protectedPost(logout, login, 204);
        protectedPost(logout, login, 401);
        db.update("UPDATE accounts SET role='ADMIN' WHERE email=?", email);
        protectedPost(simulate, fan, 401);
        String admin = call("login", email, PASSWORD, 200, "ADMIN");
        protectedPost(simulate, admin, 200);
        protectedPost("/api/matches/other/simulate", admin, 404);
        protectedPost(logout, admin, 204);
        protectedPost(simulate, admin, 401);
    }

    @Test
    void rejectsBadSignupAndRoleInjection() throws Exception {
        call("signup", "invalid", PASSWORD, 400, null);
        call("signup", "other@example.org", "short", 400, null);
        call("signup", "other@example.org", "\u00e9".repeat(40), 400, null);
        mvc.perform(post("/api/auth/signup").contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", "Test", "email", "fake@example.org",
                        "password", PASSWORD, "role", "ADMIN")))).andExpect(status().isBadRequest());
    }

    @Test
    void rateLimit() throws Exception {
        for (int i = 0; i < 10; i++) call("login", "limit@example.org", PASSWORD, 401, null);
        call("login", "limit@example.org", PASSWORD, 429, null);
    }
}
