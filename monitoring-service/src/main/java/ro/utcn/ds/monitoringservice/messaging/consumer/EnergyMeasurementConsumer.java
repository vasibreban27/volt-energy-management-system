package ro.utcn.ds.monitoringservice.messaging.consumer;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Component
@Profile("messaging")
@RequiredArgsConstructor
public class EnergyMeasurementConsumer {
    private static final Logger log = LoggerFactory.getLogger(EnergyMeasurementConsumer.class);
    private final ConsumptionService service;
    private final JsonMapper mapper;

    @RabbitListener(queues = "${app.ingest.queue:meter.readings.queue}", containerFactory = "dataRabbitListenerContainerFactory")
    public void onMessage(String json) {
        JsonNode node = mapper.readTree(json);
        JsonNode timestamp = node.get("timestamp");
        EnergyMeasurementMessage message = new EnergyMeasurementMessage(
                timestamp.isNumber() ? Instant.ofEpochMilli(timestamp.asLong()) : Instant.parse(timestamp.asText()),
                UUID.fromString(node.get("device_id").asText()),
                new BigDecimal(node.get("measurement_value").asText())
        );
        service.ingest(message);
        log.info("Consumed measurement deviceId={} timestamp={} energyKwh={}",
                message.deviceId(), message.timestamp(), message.measurementValue());
    }
}
