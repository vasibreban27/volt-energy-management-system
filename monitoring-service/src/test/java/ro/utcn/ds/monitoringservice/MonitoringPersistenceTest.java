package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ro.utcn.ds.monitoringservice.dto.request.DeviceSyncEvent;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MonitoringPersistenceTest.Postgres.class)
class MonitoringPersistenceTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class Postgres {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgresContainer() {
            return new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("monitoring_test").withUsername("test").withPassword("test");
        }
    }

    @Autowired ConsumptionService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void outOfOrderDeviceEventsAndDuplicateReadingsKeepCorrectTotal() {
        UUID id = UUID.randomUUID();
        UUID currentOwner = UUID.randomUUID();
        UUID oldOwner = UUID.randomUUID();
        service.synchronizeDevice(new DeviceSyncEvent("DEVICE_UPDATED", id, "Meter",
                new BigDecimal("5.0"), currentOwner, 2L));
        service.synchronizeDevice(new DeviceSyncEvent("DEVICE_CREATED", id, "Old name",
                new BigDecimal("4.0"), oldOwner, 1L));

        Instant first = Instant.parse("2026-11-21T10:10:00Z");
        service.ingest(new EnergyMeasurementMessage(first, id, new BigDecimal("0.45")));
        service.ingest(new EnergyMeasurementMessage(first, id, new BigDecimal("0.45")));
        service.ingest(new EnergyMeasurementMessage(Instant.parse("2026-11-21T10:20:00Z"), id,
                new BigDecimal("0.55")));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                currentOwner.toString(), "", List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
        var day = service.daily(id, LocalDate.parse("2026-11-21"));
        assertEquals(0, new BigDecimal("1.00").compareTo(day.hourlyConsumption().get(10).energyKwh()));
        assertEquals(currentOwner, jdbc.queryForObject("SELECT user_id FROM monitored_devices WHERE id = ?",
                UUID.class, id));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM energy_readings WHERE device_id = ?",
                Integer.class, id));
    }

    @Test
    void thresholdCrossingCreatesOneDurableAlertWithExactHourlyTotal() throws Exception {
        UUID id = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        service.synchronizeDevice(new DeviceSyncEvent("DEVICE_CREATED", id, "Meter",
                new BigDecimal("0.50"), owner, 1L));
        Instant first = Instant.parse("2026-11-21T10:00:00Z");
        service.ingest(new EnergyMeasurementMessage(first, id, new BigDecimal("0.10")));
        service.ingest(new EnergyMeasurementMessage(first.plusSeconds(600), id, new BigDecimal("0.20")));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM overconsumption_alerts WHERE device_id = ?",
                Integer.class, id));
        service.ingest(new EnergyMeasurementMessage(first.plusSeconds(1200), id, new BigDecimal("0.30")));
        service.ingest(new EnergyMeasurementMessage(first.plusSeconds(1200), id, new BigDecimal("0.30")));
        assertEquals(0, new BigDecimal("0.60").compareTo(jdbc.queryForObject("""
                SELECT energy_kwh FROM hourly_consumption WHERE device_id = ? AND hour_start = ?
                """, BigDecimal.class, id, java.sql.Timestamp.from(first))));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM overconsumption_alerts WHERE device_id = ?",
                Integer.class, id));
        assertEquals(0, new BigDecimal("0.60").compareTo(jdbc.queryForObject("""
                SELECT energy_kwh FROM overconsumption_alerts WHERE device_id = ?
                """, BigDecimal.class, id)));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                owner.toString(), "", List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
        mvc.perform(get("/api/consumption/alerts"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Monitoring-Replica", "monitoring-1"))
                .andExpect(jsonPath("$[0].deviceId").value(id.toString()))
                .andExpect(jsonPath("$[0].energyKwh").value(0.60));
    }

    @Test
    void unauthenticatedRequestHasConsistentJsonError() throws Exception {
        mvc.perform(get("/api/consumption/daily")
                        .param("deviceId", UUID.randomUUID().toString())
                        .param("date", "2026-11-21"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/consumption/daily"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void missingDeviceHasConsistentJsonError() throws Exception {
        mvc.perform(get("/api/consumption/daily")
                        .param("deviceId", UUID.randomUUID().toString())
                        .param("date", "2026-11-21"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
