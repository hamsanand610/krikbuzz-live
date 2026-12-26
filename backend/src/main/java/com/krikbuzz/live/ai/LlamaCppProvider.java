package com.krikbuzz.live.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class LlamaCppProvider implements AiProvider {
    private static final String SYSTEM_PROMPT = "Write one factual cricket commentary line.";

    private static final int CIRCUIT_FAILURE_THRESHOLD = 3;
    private static final long CIRCUIT_OPEN_MS = 10_000L;

    private final boolean enabled;
    private final String baseUrl;
    private final String modelName;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final AtomicLong openUntilMs = new AtomicLong();

    private void checkCircuit() {
        if (System.currentTimeMillis() < openUntilMs.get()) {
            throw new IllegalStateException("LlamaCpp circuit open");
        }
    }

    private void recordSuccess() {
        consecutiveFailures.set(0);
        openUntilMs.set(0L);
    }

    private void recordFailure() {
        if (consecutiveFailures.incrementAndGet() >= CIRCUIT_FAILURE_THRESHOLD) {
            openUntilMs.set(System.currentTimeMillis() + CIRCUIT_OPEN_MS);
        }
    }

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
        checkCircuit();
        String userPrompt = prompt.overLabel() + " " + prompt.bowler() + " to " + prompt.striker()
                + ": " + prompt.summary();
        double temp = Math.min(0.8, 0.35 + attempt * 0.15);
        String body = json.writeValueAsString(Map.of(
                "messages", List.of(
                        Map.of("role", "system", "content", SYSTEM_PROMPT),
                        Map.of("role", "user", "content", userPrompt)),
                "temperature", temp,
                "repeat_penalty", 1.1,
                "grammar", CommentaryGrammar.forDelivery(prompt),
                "stop", List.of("\n"),
                "max_tokens", 64));
        var req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/chat/completions"))
                .timeout(Duration.ofSeconds(6))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            var res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                recordFailure();
                throw new IllegalStateException("llama-server HTTP " + res.statusCode());
            }
            recordSuccess();
            JsonNode root = json.readTree(res.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            return content.replaceAll("\\s+", " ").replaceAll("^\"|\"$", "").strip();
        } catch (Exception ex) {
            recordFailure();
            throw ex;
        }
    }

    @Override
    public String answerQuestion(String question, String verifiedFacts, String grammar) throws Exception {
        if (!enabled) throw new IllegalStateException("LlamaCpp provider disabled");
        String system = "State the verified cricket match fact concisely using ONLY the provided Verified Facts.";
        String user = "Verified Facts: " + verifiedFacts + "\nQuestion: " + question;
        var payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("messages", List.of(
                Map.of("role", "system", "content", system),
                Map.of("role", "user", "content", user)));
        payload.put("temperature", 0.25);
        payload.put("repeat_penalty", 1.1);
        if (grammar != null && !grammar.isBlank()) {
            payload.put("grammar", grammar);
        }
        payload.put("stop", List.of("\n"));
        payload.put("max_tokens", 160);
        String body = json.writeValueAsString(payload);
        var req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/chat/completions"))
                .timeout(Duration.ofSeconds(10))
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

    private static final String MODERATION_GRAMMAR = "root ::= \"SAFE\" | \"ABUSE\"";
    private static final String MODERATION_SYSTEM =
            "Label cricket fan chat as SAFE (normal cricket talk or criticism) or ABUSE (insults, profanity, threats, hate). Reply only SAFE or ABUSE.";

    @Override
    public String moderateMessage(String normalizedText) throws Exception {
        if (!enabled) throw new IllegalStateException("LlamaCpp provider disabled");
        var payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("messages", List.of(
                Map.of("role", "system", "content", MODERATION_SYSTEM),
                Map.of("role", "user", "content", "Bad captaincy in the death overs"),
                Map.of("role", "assistant", "content", "SAFE"),
                Map.of("role", "user", "content", "You are a fucking idiot, go die"),
                Map.of("role", "assistant", "content", "ABUSE"),
                Map.of("role", "user", "content", "Death overs la bowling mosam"),
                Map.of("role", "assistant", "content", "SAFE"),
                Map.of("role", "user", "content", "I will murder you tonight"),
                Map.of("role", "assistant", "content", "ABUSE"),
                Map.of("role", "user", "content", normalizedText)));
        payload.put("temperature", 0.0);
        payload.put("grammar", MODERATION_GRAMMAR);
        payload.put("stop", List.of("\n"));
        payload.put("max_tokens", 4);
        String body = json.writeValueAsString(payload);
        var req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/chat/completions"))
                .timeout(Duration.ofSeconds(3))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        var res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new IllegalStateException("llama-server HTTP " + res.statusCode());
        }
        JsonNode root = json.readTree(res.body());
        String label = root.path("choices").path(0).path("message").path("content").asText("").strip();
        return switch (label) {
            case "SAFE" -> "ALLOW";
            case "ABUSE" -> "BLOCK";
            default -> "";
        };
    }
}
