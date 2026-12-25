package com.krikbuzz.live.auth;

import io.jsonwebtoken.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Accounts {
    public record User(UUID id, String email, String name, String role) {}
    public record Identity(User user, UUID session) {}
    record Result(String token, User user) {}
    private static final String ISSUER = "krikbuzz-live";
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(11);
    private final String dummy = passwords.encode(UUID.randomUUID().toString());
    private final SecretKey key;
    private final JwtParser parser;

    Accounts(JdbcTemplate db, @Value("${JWT_SECRET}") String encoded) {
        this.db = db;
        byte[] bytes = Base64.getDecoder().decode(encoded);
        if (bytes.length != 32) throw new IllegalStateException("Expected a 256-bit signing key");
        key = new SecretKeySpec(bytes, "HmacSHA256");
        Arrays.fill(bytes, (byte) 0);
        parser = Jwts.parser().requireIssuer(ISSUER).keyLocator(header -> {
            if (!"HS256".equals(header.getAlgorithm()) || header.containsKey("zip")) {
                throw new UnsupportedJwtException("Unsupported token");
            }
            return key;
        }).build();
    }

    @Transactional
    public Result signup(String email, String password, String name) {
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO accounts(id,email,display_name,password_hash) VALUES (?,?,?,?)",
                id, email, name, passwords.encode(password));
        return issue(new User(id, email, name, "FAN"));
    }

    @Transactional
    public Result login(String email, String password) {
        var rows = db.queryForList("SELECT * FROM accounts WHERE email=?", email);
        String hash = rows.isEmpty() ? dummy : (String) rows.getFirst().get("password_hash");
        if (!passwords.matches(password, hash) || rows.isEmpty()) return null;
        var row = rows.getFirst();
        return issue(new User((UUID) row.get("id"), email, (String) row.get("display_name"),
                (String) row.get("role")));
    }

    private Result issue(User user) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Date expiry = Date.from(now.plusSeconds(900));
        String token = Jwts.builder().issuer(ISSUER).subject(user.id().toString()).id(id.toString())
                .claim("role", user.role()).issuedAt(Date.from(now)).expiration(expiry)
                .signWith(key, Jwts.SIG.HS256).compact();
        db.update("DELETE FROM access_sessions WHERE expires_at <= now()");
        db.update("INSERT INTO access_sessions VALUES (?,?,?)", id, user.id(), new java.sql.Timestamp(expiry.getTime()));
        return new Result(token, user);
    }

    public Identity verify(String token) {
        try {
            var claims = parser.parseSignedClaims(token).getPayload();
            if (claims.getExpiration() == null) return null;
            UUID id = UUID.fromString(claims.getId());
            UUID account = UUID.fromString(claims.getSubject());
            return db.query("""
                    SELECT a.email,a.display_name,a.role FROM access_sessions s
                    JOIN accounts a ON a.id=s.account_id
                    WHERE s.id=? AND a.id=? AND s.expires_at>now() AND a.role=?
                    """, (r, i) -> new Identity(new User(account, r.getString(1), r.getString(2),
                    r.getString(3)), id), id, account, claims.get("role", String.class))
                    .stream().findFirst().orElse(null);
        } catch (JwtException | IllegalArgumentException invalid) {
            return null;
        }
    }

    void logout(UUID session) {
        db.update("DELETE FROM access_sessions WHERE id=?", session);
    }
}
