package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.Test;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.messaging.consumer.EnergyMeasurementConsumer;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.*;

class EnergyMeasurementConsumerTest {
    @Test
    void acceptsAssignmentEpochMillisAndExistingIsoTimestamps() {
        ConsumptionService service = mock(ConsumptionService.class);
        EnergyMeasurementConsumer consumer = new EnergyMeasurementConsumer(service, new JsonMapper());
        UUID id = UUID.randomUUID();
        Instant timestamp = Instant.parse("2026-11-22T10:10:00Z");
        String fields = ",\"device_id\":\"" + id + "\",\"measurement_value\":0.10}";

        consumer.onMessage("{\"timestamp\":" + timestamp.toEpochMilli() + fields);
        consumer.onMessage("{\"timestamp\":\"" + timestamp + "\"" + fields);

        verify(service, times(2)).ingest(new EnergyMeasurementMessage(timestamp, id, new BigDecimal("0.1")));
    }
}
