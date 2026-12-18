package ro.utcn.ds.websocketservice.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import ro.utcn.ds.websocketservice.websocket.SupportWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
public class SupportConsumer {
    private final SupportWebSocketHandler sockets;
    private final JsonMapper mapper;

    public SupportConsumer(SupportWebSocketHandler sockets, JsonMapper mapper) {
        this.sockets = sockets;
        this.mapper = mapper;
    }

    @RabbitListener(queues = "support.websocket.queue")
    public void onReply(String json) {
        var event = mapper.readTree(json);
        if (!"SUPPORT_REPLY".equals(event.path("type").asText())) {
            throw new IllegalArgumentException("Unsupported support event");
        }
        UUID userId = UUID.fromString(event.get("userId").asText());
        sockets.sendToUser(userId, json);
    }
}
