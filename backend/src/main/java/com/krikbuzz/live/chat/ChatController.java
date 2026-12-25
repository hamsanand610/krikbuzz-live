package com.krikbuzz.live.chat;

import com.krikbuzz.live.auth.Accounts;
import com.krikbuzz.live.scoring.MatchLedger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}/chat")
class ChatController {
    record PostChat(@NotBlank @Size(max = 500) String text) {}
    record ChatHistory(List<ChatService.ChatMessage> messages) {}

    private final ChatService chat;

    ChatController(ChatService chat) { this.chat = chat; }

    @GetMapping
    ChatHistory list(@PathVariable String id) {
        return new ChatHistory(chat.recent(id));
    }

    @PostMapping
    ResponseEntity<ChatService.ChatMessage> post(@PathVariable String id,
                                                 @Valid @RequestBody PostChat input,
                                                 @AuthenticationPrincipal Accounts.Identity identity) {
        var saved = chat.post(id, identity.user().id(), identity.user().name(), input.text());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @ExceptionHandler(MatchLedger.UnknownMatch.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Map<String, String> unknown() { return Map.of("error", "unknown_match"); }

    @ExceptionHandler(ChatService.InvalidMessage.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> invalid() { return Map.of("error", "invalid_message"); }

    @ExceptionHandler(ChatService.RateLimited.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    Map<String, String> rateLimited() { return Map.of("error", "rate_limited"); }

    @ExceptionHandler(ChatModeration.Unavailable.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Map<String, String> unavailable() { return Map.of("error", "moderation_unavailable"); }

    @ExceptionHandler(ChatService.Moderated.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    Map<String, String> moderated() { return Map.of("error", "moderation_rejected"); }
}
