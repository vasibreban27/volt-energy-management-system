package ro.utcn.ds.simulator;

import org.junit.jupiter.api.Test;
import ro.utcn.ds.simulator.device.DeviceRegistry;
import ro.utcn.ds.simulator.device.DeviceSyncConsumer;
import ro.utcn.ds.simulator.device.SimulatorPartition;
import ro.utcn.ds.simulator.generator.MeasurementGenerator;
import ro.utcn.ds.simulator.generator.SyntheticEnergy;
import ro.utcn.ds.simulator.messaging.MessagePublisher;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SimulatorTest {
    private static final Instant EVENING = Instant.parse("2026-11-23T18:00:00Z");
    private final SyntheticEnergy energy = new SyntheticEnergy(Duration.ofMinutes(10), "UTC");

    @Test
    void syncEventsPreserveNameAndRemoveDevices() {
        DeviceRegistry registry = new DeviceRegistry();
        DeviceSyncConsumer consumer = new DeviceSyncConsumer(registry, new JsonMapper());
        UUID id = UUID.randomUUID();

        consumer.onMessage("{\"eventId\":1,\"eventType\":\"DEVICE_CREATED\",\"deviceId\":\"" + id
                + "\",\"name\":\"Frigider\"}");
        assertEquals(List.of(new DeviceRegistry.ActiveDevice(id, "Frigider")), registry.activeDevices());
        consumer.onMessage("{\"eventId\":2,\"eventType\":\"DEVICE_DELETED\",\"deviceId\":\"" + id + "\"}");
        assertTrue(registry.activeIds().isEmpty());
        consumer.onMessage("{\"eventId\":1,\"eventType\":\"DEVICE_UPDATED\",\"deviceId\":\"" + id + "\"}");
        assertTrue(registry.activeIds().isEmpty());
    }

    @Test
    void applianceProfilesProduceDistinctReproducibleTwelveSlotSeries() {
        UUID fridge = UUID.fromString("20000000-0000-4000-8000-000000000001");
        UUID washer = UUID.fromString("20000000-0000-4000-8000-000000000002");
        UUID general = UUID.fromString("20000000-0000-4000-8000-000000000003");
        assertEquals(SyntheticEnergy.Profile.REFRIGERATOR, energy.profileFor("Frigider bucătărie"));
        assertEquals(SyntheticEnergy.Profile.WASHING_MACHINE, energy.profileFor("Mașină de spălat"));
        assertEquals(SyntheticEnergy.Profile.GENERAL, energy.profileFor("Smart meter"));

        List<BigDecimal> fridgeSeries = series(fridge, "Frigider", EVENING);
        List<BigDecimal> washerSeries = series(washer, "Mașină de spălat", EVENING);
        List<BigDecimal> generalSeries = series(general, "Smart meter", EVENING);
        assertEquals(12, fridgeSeries.size());
        assertNotEquals(fridgeSeries, washerSeries);
        assertNotEquals(fridgeSeries, generalSeries);
        assertNotEquals(washerSeries, generalSeries);
        assertTrue(new HashSet<>(fridgeSeries).size() > 1, "Refrigerator must cycle on and off");
        assertTrue(new HashSet<>(washerSeries).size() > 1, "Washing machine must change phase");
        assertTrue(new HashSet<>(generalSeries).size() > 1, "General load must fluctuate");
        assertEquals(washerSeries, series(washer, "Mașină de spălat", EVENING));
        for (var value : fridgeSeries) assertTrue(value.signum() > 0 && value.compareTo(new BigDecimal("0.04")) < 0);
        for (var value : washerSeries) assertTrue(value.signum() > 0 && value.compareTo(new BigDecimal("0.3")) < 0);
        for (var value : generalSeries) assertTrue(value.signum() > 0 && value.compareTo(new BigDecimal("0.3")) < 0);
    }

    @Test
    void devicesWithTheSameProfileHaveIndependentSeries() {
        UUID first = UUID.fromString("20000000-0000-4000-8000-000000000011");
        UUID second = UUID.fromString("20000000-0000-4000-8000-000000000012");
        List<BigDecimal> firstSeries = series(first, "Smart meter", EVENING);
        List<BigDecimal> secondSeries = series(second, "Smart meter", EVENING);
        assertNotEquals(firstSeries, secondSeries);
        assertEquals(firstSeries, series(first, "Smart meter", EVENING));
    }

    @Test
    void publishesOneReadingPerDeviceAndSlot() {
        DeviceRegistry registry = new DeviceRegistry();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        registry.apply(first, 2, true, "Frigider");
        registry.apply(second, 3, true, "Smart meter");
        MessagePublisher publisher = mock(MessagePublisher.class);
        MeasurementGenerator generator = new MeasurementGenerator(
                registry, publisher, new JsonMapper(), energy, new SimulatorPartition(0, 1));

        generator.publishForActiveDevices(Instant.parse("2026-11-23T18:03:00Z"));
        generator.publishForActiveDevices(Instant.parse("2026-11-23T18:04:00Z"));
        generator.publishForActiveDevices(Instant.parse("2026-11-23T18:13:00Z"));

        var captured = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(publisher, times(4)).publishReading(captured.capture());
        var messages = captured.getAllValues().stream().map(json -> new JsonMapper().readTree(json)).toList();
        for (UUID id : List.of(first, second)) {
            var readings = messages.stream().filter(node -> node.get("device_id").asText().equals(id.toString())).toList();
            assertEquals(2, readings.size());
            assertEquals(List.of(EVENING.toEpochMilli(), EVENING.plus(Duration.ofMinutes(10)).toEpochMilli()),
                    readings.stream().map(node -> node.get("timestamp").asLong()).toList());
            for (var reading : readings) assertTrue(reading.get("measurement_value").asDouble() > 0);
        }
    }

    @Test
    void retriesTheSameValueAndTimestampAfterPublishFailure() {
        DeviceRegistry registry = new DeviceRegistry();
        registry.apply(UUID.randomUUID(), 1, true, "Frigider");
        MessagePublisher publisher = mock(MessagePublisher.class);
        doThrow(new IllegalStateException("broker down")).doNothing()
                .when(publisher).publishReading(anyString());
        MeasurementGenerator generator = new MeasurementGenerator(
                registry, publisher, new JsonMapper(), energy, new SimulatorPartition(0, 1));

        generator.publishForActiveDevices(EVENING);
        generator.publishForActiveDevices(EVENING.plus(Duration.ofMinutes(10)));

        // The failed 18:00 reading is retried unchanged, and the 18:10 reading is not skipped.
        var captured = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(publisher, times(3)).publishReading(captured.capture());
        assertEquals(captured.getAllValues().get(0), captured.getAllValues().get(1));
        assertEquals(EVENING.plus(Duration.ofMinutes(10)).toEpochMilli(),
                new JsonMapper().readTree(captured.getAllValues().get(2)).get("timestamp").asLong());
    }

    @Test
    void aDelayedRunCatchesUpEveryMissedSlotInOrder() {
        DeviceRegistry registry = new DeviceRegistry();
        registry.apply(UUID.randomUUID(), 1, true, "Smart meter");
        MessagePublisher publisher = mock(MessagePublisher.class);
        MeasurementGenerator generator = new MeasurementGenerator(
                registry, publisher, new JsonMapper(), energy, new SimulatorPartition(0, 1));

        generator.publishForActiveDevices(EVENING);
        generator.publishForActiveDevices(EVENING.plus(Duration.ofMinutes(41)));

        var captured = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(publisher, times(5)).publishReading(captured.capture());
        assertEquals(List.of(0L, 10L, 20L, 30L, 40L), captured.getAllValues().stream()
                .map(json -> (new JsonMapper().readTree(json).get("timestamp").asLong() - EVENING.toEpochMilli()) / 60_000)
                .toList());
    }

    @Test
    void threeInstancesPublishEveryDeviceExactlyOnce() {
        DeviceRegistry registry = new DeviceRegistry();
        for (int i = 0; i < 30; i++) registry.apply(new UUID(0, i), i, true, "Smart meter " + i);
        var publishedIds = new HashSet<String>();
        for (int index = 0; index < 3; index++) {
            SimulatorPartition partition = new SimulatorPartition(index, 3);
            assertEquals("sync.simulator.devices." + index, partition.queueName());
            MessagePublisher publisher = mock(MessagePublisher.class);
            new MeasurementGenerator(registry, publisher, new JsonMapper(), energy, partition)
                    .publishForActiveDevices(EVENING);
            var captured = org.mockito.ArgumentCaptor.forClass(String.class);
            verify(publisher, atLeastOnce()).publishReading(captured.capture());
            for (String json : captured.getAllValues()) {
                String id = new JsonMapper().readTree(json).get("device_id").asText();
                assertTrue(publishedIds.add(id), "Device published by more than one instance: " + id);
            }
        }
        assertEquals(30, publishedIds.size());
        assertEquals("sync.simulator.devices", new SimulatorPartition(0, 1).queueName());
        assertThrows(IllegalArgumentException.class, () -> new SimulatorPartition(3, 3));
        // Swarm slots are 1-based and override the index.
        assertEquals(0, new SimulatorPartition(0, 3, 1).index());
        assertEquals(2, new SimulatorPartition(0, 3, 3).index());
        assertEquals("sync.simulator.devices.2", new SimulatorPartition(0, 3, 3).queueName());
        assertThrows(IllegalArgumentException.class, () -> new SimulatorPartition(0, 3, 4));
    }

    @Test
    void rejectsNonPositiveInterval() {
        assertThrows(IllegalArgumentException.class, () -> new SyntheticEnergy(Duration.ZERO, "UTC"));
        assertThrows(IllegalArgumentException.class, () -> new SyntheticEnergy(Duration.ofMillis(500), "UTC"));
        assertThrows(IllegalArgumentException.class, () -> new SyntheticEnergy(Duration.ofMinutes(7), "UTC"));
    }

    private List<BigDecimal> series(UUID id, String name, Instant start) {
        var values = new ArrayList<BigDecimal>();
        for (int i = 0; i < 12; i++) {
            values.add(energy.forInterval(id, name, start.plus(Duration.ofMinutes(i * 10L))));
        }
        return values;
    }
}
