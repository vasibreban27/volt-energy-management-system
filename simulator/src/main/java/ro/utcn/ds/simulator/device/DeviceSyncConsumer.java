package ro.utcn.ds.simulator.device;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
public class DeviceSyncConsumer {
    private static final Logger log = LoggerFactory.getLogger(DeviceSyncConsumer.class);
    private final DeviceRegistry registry;
    private final JsonMapper mapper;

    public DeviceSyncConsumer(DeviceRegistry registry, JsonMapper mapper) {
        this.registry = registry;
        this.mapper = mapper;
    }

    @RabbitListener(queues = "#{@simulatorPartition.queueName()}", containerFactory = "syncRabbitListenerContainerFactory")
    public void onMessage(String json) {
        JsonNode node = mapper.readTree(json);
        String action = node.get("eventType").asText();
        if (!action.equals("DEVICE_CREATED") && !action.equals("DEVICE_UPDATED")
                && !action.equals("DEVICE_ASSIGNED") && !action.equals("DEVICE_UNASSIGNED")
                && !action.equals("DEVICE_DELETED")) return;
        UUID id = UUID.fromString(node.get("deviceId").asText());
        long eventId = node.hasNonNull("eventId") ? node.get("eventId").asLong() : 0;
        boolean active = !"DEVICE_DELETED".equals(action);
        registry.apply(id, eventId, active,
                node.hasNonNull("name") ? node.get("name").asText() : null);
        log.debug("Device {} active={} eventId={}", id, active, eventId);
    }
}
