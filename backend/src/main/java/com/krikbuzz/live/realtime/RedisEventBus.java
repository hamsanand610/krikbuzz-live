package com.krikbuzz.live.realtime;

import com.krikbuzz.live.scoring.CommittedChat;
import com.krikbuzz.live.scoring.CommittedCommentary;
import com.krikbuzz.live.scoring.CommittedDelivery;
import com.krikbuzz.live.scoring.CommittedSummary;
import com.krikbuzz.live.scoring.MatchSocket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * G1: Cross-instance Redis Pub/Sub propagation for post-commit deliveries, chat,
 * AI commentary, and AI innings summaries. PostgreSQL remains authoritative.
 */
@Component
@ConditionalOnProperty(name = "krikbuzz.redis.enabled", havingValue = "true")
public class RedisEventBus implements MessageListener {
    public static final String CHANNEL = "krikbuzz:events";
    private static final System.Logger LOG = System.getLogger(RedisEventBus.class.getName());

    private final String instanceId = UUID.randomUUID().toString();
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final MatchSocket socket;

    public RedisEventBus(StringRedisTemplate redis, ObjectMapper json, MatchSocket socket) {
        this.redis = redis;
        this.json = json;
        this.socket = socket;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDelivery(CommittedDelivery event) {
        publish("delivery", event.matchId(), Map.of("seq", event.ball().seq()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChat(CommittedChat event) {
        publish("chat", event.matchId(), event.payload());
    }

    @EventListener
    public void onCommentary(CommittedCommentary event) {
        publish("commentary", event.matchId(), event);
    }

    @EventListener
    public void onSummary(CommittedSummary event) {
        publish("summary", event.matchId(), event);
    }

    private void publish(String kind, String matchId, Object payload) {
        try {
            String envelope = json.writeValueAsString(Map.of(
                    "origin", instanceId,
                    "kind", kind,
                    "matchId", matchId,
                    "payload", payload));
            redis.convertAndSend(CHANNEL, envelope);
        } catch (Exception ex) {
            LOG.log(System.Logger.Level.WARNING, "Redis publish skipped ({0}): {1}", kind, ex.getClass().getSimpleName());
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String raw = new String(message.getBody(), StandardCharsets.UTF_8);
            JsonNode root = json.readTree(raw);
            if (instanceId.equals(root.path("origin").asText())) return;
            String kind = root.path("kind").asText();
            String matchId = root.path("matchId").asText();
            JsonNode payload = root.get("payload");
            switch (kind) {
                case "delivery" -> socket.onRemoteDelivery(matchId);
                case "chat" -> socket.onRemoteChat(matchId, json.treeToValue(payload, Object.class));
                case "commentary" -> socket.onRemoteCommentary(json.treeToValue(payload, CommittedCommentary.class));
                case "summary" -> socket.onRemoteSummary(json.treeToValue(payload, CommittedSummary.class));
                default -> {}
            }
        } catch (Exception ex) {
            LOG.log(System.Logger.Level.WARNING, "Redis message ignored: {0}", ex.getClass().getSimpleName());
        }
    }

    @Configuration
    @ConditionalOnProperty(name = "krikbuzz.redis.enabled", havingValue = "true")
    static class ListenerConfig {
        @Bean
        RedisMessageListenerContainer krikbuzzRedisListenerContainer(
                RedisConnectionFactory factory, RedisEventBus bus) {
            var container = new RedisMessageListenerContainer();
            container.setConnectionFactory(factory);
            container.addMessageListener(bus, new ChannelTopic(CHANNEL));
            return container;
        }
    }
}
