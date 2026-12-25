package com.krikbuzz.live.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class LlamaCppProvider implements AiProvider {
    private static final String SYSTEM_PROMPT =
            "Rewrite the cricket delivery into ONE short, natural sentence ending with a period. "
                    + "Example: 'Over 0.1: Orin to Veyan, four runs, boundary.' -> "
                    + "'Orin bowls to Veyan in over 0.1, and Veyan hits a boundary for 4 runs.' "
                    + "Use ONLY the given over, bowler, batter, and outcome. Never add chase, innings, strikeout, or extra numbers.";

    private final boolean enabled;
    private final String baseUrl;
    private final String modelName;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public LlamaCppProvider(
            @Value("${AI_PROVIDER:llamacpp}") String provider,
            @Value("${LLAMA_CPP_URL:http://127.0.0.1:8091}") String baseUrl,
            @Value("${LLAMA_CPP_MODEL:Qwen2.5-0.5B-Instruct-Q4_K_M}") String modelName,
            ObjectMapper json) {
        this.enabled = "llamacpp".equalsIgnoreCase(provider == null ? "" : provider.strip());
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.modelName = modelName;
        this.json = json;
    }

    @Override
    public String name() {
        return "llamacpp:" + modelName;
    }

    @Override
    public boolean isAvailable() {
        if (!enabled) return false;
        try {
            var req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/health"))
                    .timeout(Duration.ofSeconds(1))
                    .GET()
                    .build();
            var res = http.send(req, HttpResponse.BodyHandlers.discarding());
            return res.statusCode() == 200;
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public String generateCommentary(CommentaryPrompt prompt, int attempt) throws Exception {
        if (!enabled) throw new IllegalStateException("LlamaCpp provider disabled");
        String userPrompt = "Over " + prompt.overLabel() + ": " + prompt.bowler() + " to " + prompt.striker()
                + ", " + prompt.summary() + ".";
        double temp = Math.min(0.8, 0.35 + attempt * 0.15);
        String body = json.writeValueAsString(Map.of(
                "messages", List.of(
                        Map.of("role", "system", "content", SYSTEM_PROMPT),
                        Map.of("role", "user", "content", userPrompt)),
                "temperature", temp,
                "repeat_penalty", 1.15,
                "grammar", CommentaryGrammar.forDelivery(prompt),
                "stop", List.of("\n"),
                "max_tokens", 48));
        var req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/chat/completions"))
                .timeout(Duration.ofSeconds(6))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        var res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new IllegalStateException("llama-server HTTP " + res.statusCode());
        }
        JsonNode root = json.readTree(res.body());
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        return content.replaceAll("\\s+", " ").replaceAll("^\"|\"$", "").strip();
    }
}
