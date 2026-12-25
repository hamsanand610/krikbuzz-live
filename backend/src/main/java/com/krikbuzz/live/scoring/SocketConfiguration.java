package com.krikbuzz.live.scoring;

import java.util.Arrays;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
class SocketConfiguration implements WebSocketConfigurer, HandshakeInterceptor {
    record Subscription(String id, long since, long watermark) {}
    private final MatchSocket socket;
    private final MatchLedger ledger;
    private final String[] allowedOrigins;

    SocketConfiguration(MatchSocket socket, MatchLedger ledger,
                        @Value("${WS_ALLOWED_ORIGINS:}") String origins) {
        this.socket = socket;
        this.ledger = ledger;
        this.allowedOrigins = origins == null || origins.isBlank()
                ? new String[0]
                : Arrays.stream(origins.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Spring's same-origin check works on direct/Vite proxy; WS_ALLOWED_ORIGINS allowlists explicit non-default proxy ports/domains.
        var reg = registry.addHandler(socket, "/ws").addInterceptors(this);
        if (allowedOrigins.length > 0) {
            reg.setAllowedOrigins(allowedOrigins);
        }
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String, Object> attributes) {
        var params = UriComponentsBuilder.fromUri(request.getURI()).build(true).getQueryParams();
        String id = params.getFirst("matchId");
        String value = params.getFirst("since");
        if (params.size() != 2 || id == null || value == null || params.get("matchId").size() != 1
                || params.get("since").size() != 1 || !id.matches("[A-Za-z0-9_-]{1,64}")
                || !value.matches("[0-9]{1,19}")) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }
        long since;
        try {
            since = Long.parseLong(value);
        } catch (NumberFormatException overflow) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }
        long watermark = ledger.cursor(id);
        if (watermark < since) {
            response.setStatusCode(watermark < 0 ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST);
            return false;
        }
        attributes.put("subscription", new Subscription(id, since, watermark));
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, Exception exception) {}
}
