package com.krikbuzz.live.auth;

import com.krikbuzz.live.realtime.DistributedRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.lang.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    record Signup(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(min=12,max=72) String password,
                  @NotBlank @Size(max=80) @Pattern(regexp="[^\\p{Cc}]+") String name) {}
    record Login(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}
    private final Accounts accounts;
    private final DistributedRateLimiter distributedRateLimiter;
    private final Map<String, Integer> attempts = new HashMap<>();
    private long reset = System.nanoTime();

    AuthController(Accounts accounts) { this(accounts, null); }

    @Autowired
    AuthController(Accounts accounts, @Nullable DistributedRateLimiter distributedRateLimiter) {
        this.accounts = accounts;
        this.distributedRateLimiter = distributedRateLimiter;
    }

    // Bound BCrypt work per direct client. Ignore untrusted forwarding headers.
    private synchronized boolean allowed(String address) {
        if (distributedRateLimiter != null) {
            Boolean dist = distributedRateLimiter.tryAcquire("auth", address == null ? "unknown" : address, 10, 60);
            if (dist != null) return dist;
        }
        long now = System.nanoTime();
        if (now - reset >= 60_000_000_000L) {
            attempts.clear();
            reset = now;
        }
        if (attempts.size() >= 4096 && !attempts.containsKey(address)) return false;
        return attempts.merge(address, 1, Integer::sum) <= 10;
    }

    private static boolean valid(String email, String password) {
        return email.matches("[!-~]+@[A-Za-z0-9.-]+[.][A-Za-z]{2,}")
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private ResponseEntity<?> error(int status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    @PostMapping("/signup")
    ResponseEntity<?> signup(@Valid @RequestBody Signup input, HttpServletRequest request) {
        if (!valid(input.email(), input.password())) return error(400, "invalid_request");
        if (!allowed(request.getRemoteAddr())) return error(429, "rate_limited");
        try {
            return ResponseEntity.ok(accounts.signup(input.email().toLowerCase(Locale.ROOT),
                    input.password(), input.name().strip()));
        } catch (DuplicateKeyException duplicate) {
            return error(409, "account_unavailable");
        }
    }

    @PostMapping("/login")
    ResponseEntity<?> login(@Valid @RequestBody Login input, HttpServletRequest request) {
        if (!valid(input.email(), input.password())) return error(400, "invalid_request");
        if (!allowed(request.getRemoteAddr())) return error(429, "rate_limited");
        var result = accounts.login(input.email().toLowerCase(Locale.ROOT), input.password());
        return result == null ? error(401, "invalid_credentials") : ResponseEntity.ok(result);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Accounts.Identity identity) {
        accounts.logout(identity.session());
    }

    @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    ResponseEntity<?> invalid() { return error(400, "invalid_request"); }
}
