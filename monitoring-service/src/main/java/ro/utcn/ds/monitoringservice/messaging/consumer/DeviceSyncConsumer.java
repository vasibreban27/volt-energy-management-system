package ro.utcn.ds.monitoringservice.messaging.consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import ro.utcn.ds.monitoringservice.dto.request.DeviceSyncEvent;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.util.UUID;

@Component
@Profile("messaging")
@RequiredArgsConstructor
public class DeviceSyncConsumer {
    private final ConsumptionService service;
    private final JsonMapper mapper;

    @RabbitListener(queues = "sync.monitoring-service", containerFactory = "syncRabbitListenerContainerFactory")
    public void onMessage(String json) {
        JsonNode node = mapper.readTree(json);
        String eventType = node.get("eventType").asText();
        UUID deviceId = UUID.fromString(node.get("deviceId").asText());
        String name = optionalText(node, "name");
        String consumption = optionalText(node, "maxConsumption");
        String assignedUser = optionalText(node, "userId");
        service.synchronizeDevice(new DeviceSyncEvent(eventType, deviceId, name,
                consumption == null ? null : new BigDecimal(consumption),
                assignedUser == null ? null : UUID.fromString(assignedUser),
                node.hasNonNull("eventId") ? node.get("eventId").asLong() : null));
    }

    private static String optionalText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
