package ro.utcn.ds.websocketservice.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import ro.utcn.ds.websocketservice.websocket.AlertWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
public class AlertConsumer {
    private final AlertWebSocketHandler sockets;
    private final JsonMapper mapper;

    public AlertConsumer(AlertWebSocketHandler sockets, JsonMapper mapper) {
        this.sockets = sockets;
        this.mapper = mapper;
    }

    @RabbitListener(queues = "alerts.websocket.queue")
    public void onAlert(String json) {
        var event = mapper.readTree(json);
        if (!"OVERCONSUMPTION".equals(event.path("type").asText())) {
            throw new IllegalArgumentException("Unsupported alert type");
        }
        UUID userId = UUID.fromString(event.get("userId").asText());
        sockets.sendToOwnerAndAdmins(userId, json);
    }
}
