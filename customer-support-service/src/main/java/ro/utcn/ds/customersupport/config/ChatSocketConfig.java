package ro.utcn.ds.customersupport.config;

import ro.utcn.ds.customersupport.websocket.ChatSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
@RequiredArgsConstructor
public class ChatSocketConfig implements WebSocketConfigurer {
    private final ChatSocketHandler handler;
    @Value("${app.allowed-origins:http://localhost:8000,http://localhost:5173}")
    private String origins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/chat").setAllowedOrigins(java.util.Arrays.stream(origins.split(","))
                .map(String::strip).filter(origin -> !origin.isEmpty()).toArray(String[]::new));
    }
}
