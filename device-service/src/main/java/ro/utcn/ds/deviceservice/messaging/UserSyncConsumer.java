package ro.utcn.ds.deviceservice.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Component
@Profile("messaging")
@RequiredArgsConstructor
public class UserSyncConsumer {
    private final UserSyncService users;
    private final ObjectMapper mapper;

    @RabbitListener(queues = "sync.device-service.users", containerFactory = "userSyncListenerFactory")
    public void onMessage(String json) {
        var node = mapper.readTree(json);
        users.apply(node.get("eventId").asLong(), node.get("eventType").asText(),
                UUID.fromString(node.get("userId").asText()));
    }
}
