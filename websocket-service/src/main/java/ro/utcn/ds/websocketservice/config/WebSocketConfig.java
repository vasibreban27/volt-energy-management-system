package ro.utcn.ds.websocketservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import ro.utcn.ds.websocketservice.websocket.AlertWebSocketHandler;
import ro.utcn.ds.websocketservice.websocket.SupportWebSocketHandler;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final AlertWebSocketHandler handler;
    private final SupportWebSocketHandler supportHandler;
    private final String[] allowedOrigins;

    public WebSocketConfig(AlertWebSocketHandler handler, SupportWebSocketHandler supportHandler,
                           @Value("${app.allowed-origins}") String allowedOrigins) {
        this.handler = handler;
        this.supportHandler = supportHandler;
        // Trim so "a, b" allows origin b as well.
        this.allowedOrigins = java.util.Arrays.stream(allowedOrigins.split(","))
                .map(String::strip).filter(origin -> !origin.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/alerts").setAllowedOrigins(allowedOrigins);
        registry.addHandler(supportHandler, "/ws/support").setAllowedOrigins(allowedOrigins);
    }
}
