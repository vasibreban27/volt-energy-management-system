package ro.utcn.ds.monitoringservice.demo;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.web.server.ResponseStatusException;
import ro.utcn.ds.monitoringservice.domain.MonitoredDevice;
import ro.utcn.ds.monitoringservice.repository.MonitoredDeviceRepository;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OverconsumptionSimulationTest {
    private final MonitoredDeviceRepository devices = mock(MonitoredDeviceRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final JsonMapper mapper = new JsonMapper();
    private final Instant now = Instant.parse("2026-12-16T14:25:30Z");
    private final OverconsumptionSimulation simulation = new OverconsumptionSimulation(
            devices, jdbc, rabbit, mapper, Clock.fixed(now, ZoneOffset.UTC));

    @Test
    void readingAlwaysTakesTheHourOverTheThreshold() {
        assertEquals(new BigDecimal("0.600"), OverconsumptionSimulation.readingAbove(new BigDecimal("0.5"), BigDecimal.ZERO));
        assertEquals(new BigDecimal("0.300"), OverconsumptionSimulation.readingAbove(new BigDecimal("0.5"), new BigDecimal("0.3")));
        assertEquals(new BigDecimal("0.400"), OverconsumptionSimulation.readingAbove(new BigDecimal("2"), new BigDecimal("2.5")));
        for (String total : new String[]{"0", "0.1", "0.499", "0.5", "7"}) {
            BigDecimal threshold = new BigDecimal("0.5");
            BigDecimal hour = new BigDecimal(total);
            assertTrue(hour.add(OverconsumptionSimulation.readingAbove(threshold, hour)).compareTo(threshold) > 0);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishesReadingToTheCentralQueueOfTheLoadBalancer() throws Exception {
        UUID deviceId = UUID.randomUUID();
        when(devices.findById(deviceId)).thenReturn(Optional.of(device(deviceId, UUID.randomUUID(), "1.000")));
        when(jdbc.query(contains("hourly_consumption"), any(ResultSetExtractor.class), eq(deviceId), any()))
                .thenReturn(new BigDecimal("0.250"));
        when(jdbc.queryForObject(contains("overconsumption_alerts"), eq(Boolean.class), eq(deviceId), any()))
                .thenReturn(false);
        doAnswer(invocation -> {
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(eq("meter.readings.exchange"), eq("meter.readings"), anyString(),
                any(CorrelationData.class));

        var result = simulation.simulate(deviceId);

        var json = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(rabbit).convertAndSend(eq("meter.readings.exchange"), eq("meter.readings"), json.capture(),
                any(CorrelationData.class));
        var reading = mapper.readTree(json.getValue());
        assertEquals(deviceId.toString(), reading.get("device_id").asText());
        assertEquals(now.toEpochMilli(), reading.get("timestamp").asLong());
        assertEquals(0, new BigDecimal("0.950").compareTo(new BigDecimal(reading.get("measurement_value").asText())));
        assertEquals(0, new BigDecimal("0.950").compareTo(result.energyKwh()));
        assertFalse(result.alreadyAlerted());
    }

    @Test
    void refusesDevicesWithoutOwner() {
        UUID deviceId = UUID.randomUUID();
        when(devices.findById(deviceId)).thenReturn(Optional.of(device(deviceId, null, "1.000")));
        var error = assertThrows(ResponseStatusException.class, () -> simulation.simulate(deviceId));
        assertEquals(409, error.getStatusCode().value());
        verifyNoInteractions(rabbit);
    }

    @Test
    void springCanCreateTheServiceWithTheMessagingProfile() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("messaging");
            context.registerBean(MonitoredDeviceRepository.class, () -> devices);
            context.registerBean(JdbcTemplate.class, () -> jdbc);
            context.registerBean("alertRabbitTemplate", RabbitTemplate.class, () -> rabbit);
            context.registerBean(JsonMapper.class, () -> mapper);
            context.register(OverconsumptionSimulation.class);
            context.refresh();
            assertNotNull(context.getBean(OverconsumptionSimulation.class));
        }
    }

    private static MonitoredDevice device(UUID id, UUID owner, String threshold) {
        MonitoredDevice device = new MonitoredDevice();
        device.setId(id);
        device.setUserId(owner);
        device.setMaxConsumption(new BigDecimal(threshold));
        device.setActive(true);
        return device;
    }
}
