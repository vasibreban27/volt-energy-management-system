package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import ro.utcn.ds.monitoringservice.domain.HourlyConsumption;
import ro.utcn.ds.monitoringservice.domain.MonitoredDevice;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.repository.HourlyConsumptionRepository;
import ro.utcn.ds.monitoringservice.repository.MonitoredDeviceRepository;
import ro.utcn.ds.monitoringservice.service.impl.ConsumptionServiceImpl;
import ro.utcn.ds.monitoringservice.security.MonitoringAccess;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsumptionServiceImplTest {
    private final MonitoredDeviceRepository devices = mock(MonitoredDeviceRepository.class);
    private final HourlyConsumptionRepository hours = mock(HourlyConsumptionRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ConsumptionServiceImpl service = new ConsumptionServiceImpl(devices, hours, jdbc,
            new MonitoringAccess(), events);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void redeliveredMeasurementDoesNotUpdateHourlyTotal() {
        UUID id = UUID.randomUUID();
        MonitoredDevice device = new MonitoredDevice();
        device.setId(id);
        when(devices.findById(id)).thenReturn(Optional.of(device));
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(0);

        service.ingest(new EnergyMeasurementMessage(Instant.parse("2026-11-21T10:10:00Z"), id,
                new BigDecimal("0.45")));

        verify(jdbc, times(1)).update(anyString(), any(Object[].class));
    }

    @Test
    void createsExactlyOneAlertWhenHourlyTotalCrossesThreshold() {
        UUID id = UUID.randomUUID();
        MonitoredDevice device = new MonitoredDevice();
        device.setId(id);
        device.setUserId(UUID.randomUUID());
        device.setMaxConsumption(new BigDecimal("0.50"));
        when(devices.findById(id)).thenReturn(Optional.of(device));
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), any(Object[].class)))
                .thenReturn(new BigDecimal("0.10"), new BigDecimal("0.30"), new BigDecimal("0.60"));

        Instant start = Instant.parse("2026-11-21T10:00:00Z");
        service.ingest(new EnergyMeasurementMessage(start, id, new BigDecimal("0.10")));
        service.ingest(new EnergyMeasurementMessage(start.plusSeconds(600), id, new BigDecimal("0.20")));
        service.ingest(new EnergyMeasurementMessage(start.plusSeconds(1200), id, new BigDecimal("0.30")));

        var alertArgs = org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(1)).update(contains("INSERT INTO overconsumption_alerts"), alertArgs.capture());
        Object[] values = alertArgs.getValue();
        assertEquals(id, values[1]);
        assertEquals(device.getUserId(), values[2]);
        assertEquals(new BigDecimal("0.60"), values[4]);
        assertEquals(new BigDecimal("0.50"), values[5]);
        verify(events, times(1)).publishEvent(any(ro.utcn.ds.monitoringservice.messaging.publisher.AlertCreated.class));
    }

    @Test
    void returnsTwentyFourUtcHoursOnlyToCurrentOwner() {
        UUID id = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        MonitoredDevice device = new MonitoredDevice();
        device.setId(id);
        device.setUserId(owner);
        when(devices.findById(id)).thenReturn(Optional.of(device));
        HourlyConsumption bucket = new HourlyConsumption();
        bucket.setHourStart(Instant.parse("2026-11-21T10:00:00Z"));
        bucket.setEnergyKwh(new BigDecimal("1.25"));
        when(hours.findByDevice_IdAndHourStartGreaterThanEqualAndHourStartLessThanOrderByHourStartAsc(
                eq(id), any(), any())).thenReturn(List.of(bucket));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                owner.toString(), "", List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));

        var result = service.daily(id, LocalDate.parse("2026-11-21"));

        assertEquals(24, result.hourlyConsumption().size());
        assertEquals(new BigDecimal("1.25"), result.hourlyConsumption().get(10).energyKwh());
        assertNull(result.hourlyConsumption().get(9).energyKwh());
        verify(hours).findByDevice_IdAndHourStartGreaterThanEqualAndHourStartLessThanOrderByHourStartAsc(
                id, Instant.parse("2026-11-21T00:00:00Z"), Instant.parse("2026-11-22T00:00:00Z"));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(), "", List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
        assertThrows(ResponseStatusException.class, () -> service.daily(id, LocalDate.parse("2026-11-21")));
    }
}
