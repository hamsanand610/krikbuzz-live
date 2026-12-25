package com.krikbuzz.live.chat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ChatModeration {
    private static final Pattern BLOCKED = Pattern.compile(
            "\\b(fuck\\w*|shit\\w*|bitch\\w*|asshole\\w*|bastard\\w*|dick\\w*|cunt\\w*|whore\\w*|slut\\w*|"
                    + "nigger\\w*|faggot\\w*|retard\\w*|kys|kill\\s+yourself|die\\s+now|hate\\s+you|"
                    + "idiot\\w*|moron\\w*|scam\\w*|stupid\\s+loser)\\b",
            Pattern.CASE_INSENSITIVE);

    private final String geminiKey;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public ChatModeration(@Value("${GEMINI_API_KEY:}") String geminiKey, ObjectMapper json) {
        this.geminiKey = geminiKey == null ? "" : geminiKey.strip();
        this.json = json;
    }

    static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT)
                .replace('0', 'o')
                .replace('1', 'i')
                .replace('3', 'e')
                .replace('4', 'a')
                .replace('5', 's')
                .replace('@', 'a')
                .replace('$', 's')
                .replaceAll("[._*\\-]+", "");
    }

    public boolean isAllowed(String text) {
        if (text == null || text.isBlank()) return false;
        if (BLOCKED.matcher(text).find() || BLOCKED.matcher(normalize(text)).find()) return false;
        if (!geminiKey.isEmpty()) {
            return classifyWithGemini(text);
        }
        return true;
    }

    private boolean classifyWithGemini(String text) {
        try {
            var body = json.writeValueAsString(java.util.Map.of(
                    "contents", java.util.List.of(java.util.Map.of(
                            "parts", java.util.List.of(java.util.Map.of(
                                    "text", "Reply ONLY with ALLOW or BLOCK. Is this live cricket fan chat message "
                                            + "free of abuse, hate speech, harassment, profanity, or threats? Message: "
                                            + text))))));
            var req = HttpRequest.newBuilder()
                    .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + geminiKey))
                    .timeout(Duration.ofSeconds(3))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            var res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                String upper = res.body().toUpperCase(Locale.ROOT);
                if (upper.contains("BLOCK")) return false;
            }
        } catch (Exception ignored) {
            // Fall back to deterministic policy filter when LLM is unreachable or rate-limited.
        }
        return true;
    }
}
