package com.krikbuzz.live.push;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/push")
class PushController {
    record Keys(@NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 64) String auth) {}
    record SubscribeRequest(
            @Size(max = 64) String matchId,
            @NotBlank @Size(max = 1024) String endpoint,
            @NotNull @Valid Keys keys) {}
    record UnsubscribeRequest(@NotBlank @Size(max = 1024) String endpoint) {}

    private final WicketPushService push;

    PushController(WicketPushService push) {
        this.push = push;
    }

    @GetMapping("/vapid-key")
    Map<String, Object> vapidKey() {
        return Map.of("publicKey", push.publicKey(), "enabled", true);
    }

    @PostMapping("/subscribe")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, String> subscribe(@Valid @RequestBody SubscribeRequest input, HttpServletRequest request) {
        push.subscribe(input.matchId(), input.endpoint(), input.keys().p256dh(), input.keys().auth(),
                request.getRemoteAddr());
        return Map.of("status", "subscribed");
    }

    @PostMapping("/unsubscribe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unsubscribe(@Valid @RequestBody UnsubscribeRequest input) {
        push.unsubscribe(input.endpoint());
    }

    @ExceptionHandler(WicketPushService.InvalidSubscription.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> invalid() { return Map.of("error", "invalid_subscription"); }

    @ExceptionHandler(WicketPushService.RateLimited.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    Map<String, String> rateLimited() { return Map.of("error", "rate_limited"); }
}
