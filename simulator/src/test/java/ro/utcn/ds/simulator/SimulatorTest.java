package ro.utcn.ds.simulator;

import org.junit.jupiter.api.Test;
import ro.utcn.ds.simulator.device.DeviceRegistry;
import ro.utcn.ds.simulator.device.DeviceSyncConsumer;
import ro.utcn.ds.simulator.generator.MeasurementGenerator;
import ro.utcn.ds.simulator.generator.SyntheticEnergy;
import ro.utcn.ds.simulator.messaging.MessagePublisher;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SimulatorTest {
    private final SyntheticEnergy energy = new SyntheticEnergy(Duration.ofMinutes(10), "UTC");

    @Test
    void syncEventsAddAndRemoveDevices() {
        DeviceRegistry registry = new DeviceRegistry();
        DeviceSyncConsumer consumer = new DeviceSyncConsumer(registry, new JsonMapper());
        UUID id = UUID.randomUUID();

        consumer.onMessage("{\"eventId\":1,\"eventType\":\"DEVICE_CREATED\",\"deviceId\":\"" + id + "\"}");
        assertEquals(List.of(id), registry.activeIds());
        consumer.onMessage("{\"eventId\":2,\"eventType\":\"DEVICE_DELETED\",\"deviceId\":\"" + id + "\"}");
        assertTrue(registry.activeIds().isEmpty());
    }

    @Test
    void nightIsQuieterThanDayAndEveningIsBusiest() {
        BigDecimal night = energy.forInterval(Instant.parse("2026-11-23T02:00:00Z"), 1, 1);
        BigDecimal day = energy.forInterval(Instant.parse("2026-11-23T12:00:00Z"), 1, 1);
        BigDecimal evening = energy.forInterval(Instant.parse("2026-11-23T19:00:00Z"), 1, 1);
        assertEquals(new BigDecimal("0.075000"), night);
        assertEquals(new BigDecimal("0.166667"), day);
        assertEquals(new BigDecimal("0.266667"), evening);
        assertTrue(night.compareTo(day) < 0);
        assertTrue(day.compareTo(evening) < 0);
        assertTrue(energy.forInterval(Instant.parse("2026-11-23T19:00:00Z"), 1, 0.95)
                .compareTo(evening) < 0);
    }

    @Test
    void publishesSyntheticReadingsForAllActiveDevices() {
        DeviceRegistry registry = new DeviceRegistry();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        registry.apply(first, 2, true);
        registry.apply(first, 1, false);
        registry.apply(second, 3, true);

        MessagePublisher publisher = mock(MessagePublisher.class);
        MeasurementGenerator generator = new MeasurementGenerator(
                registry, publisher, new JsonMapper(), energy);
        long before = Instant.now().toEpochMilli();
        generator.publishForActiveDevices();
        generator.publishForActiveDevices();

        var captured = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(publisher, times(4)).publishReading(captured.capture());
        List<String> messages = captured.getAllValues();
        for (UUID id : List.of(first, second)) {
            var readings = messages.stream().map(json -> new JsonMapper().readTree(json))
                    .filter(node -> node.get("device_id").asText().equals(id.toString())).toList();
            assertEquals(2, readings.size());
            for (var node : readings) {
                assertTrue(node.get("timestamp").isNumber());
                assertTrue(node.get("timestamp").asLong() >= before);
                assertTrue(node.get("timestamp").asLong() <= Instant.now().toEpochMilli());
                double value = node.get("measurement_value").asDouble();
                assertTrue(value > 0 && value <= 0.336, "Energy must fit a 10-minute simulated load");
            }
        }
    }

    @Test
    void retriesTheSameValueAndTimestampAfterPublishFailure() {
        DeviceRegistry registry = new DeviceRegistry();
        registry.apply(UUID.randomUUID(), 1, true);
        MessagePublisher publisher = mock(MessagePublisher.class);
        doThrow(new IllegalStateException("broker down")).doNothing()
                .when(publisher).publishReading(anyString());
        MeasurementGenerator generator = new MeasurementGenerator(
                registry, publisher, new JsonMapper(), energy);

        generator.publishForActiveDevices();
        generator.publishForActiveDevices();

        var captured = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(publisher, times(2)).publishReading(captured.capture());
        assertEquals(captured.getAllValues().get(0), captured.getAllValues().get(1));
    }

    @Test
    void rejectsNonPositiveInterval() {
        assertThrows(IllegalArgumentException.class, () -> new SyntheticEnergy(Duration.ZERO, "UTC"));
    }
}
