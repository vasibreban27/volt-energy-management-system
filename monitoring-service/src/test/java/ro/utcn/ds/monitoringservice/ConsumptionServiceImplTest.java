package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final ConsumptionServiceImpl service = new ConsumptionServiceImpl(devices, hours, jdbc,
            new MonitoringAccess());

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
