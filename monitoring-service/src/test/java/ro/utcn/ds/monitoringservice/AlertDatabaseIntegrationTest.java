package ro.utcn.ds.monitoringservice;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import ro.utcn.ds.monitoringservice.dto.request.DeviceSyncEvent;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.service.AlertQueryService;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=${ALERT_TEST_DB_URL}",
        "spring.datasource.username=${ALERT_TEST_DB_USER}",
        "spring.datasource.password=${ALERT_TEST_DB_PASSWORD}",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "ALERT_TEST_DB_URL", matches = ".+")
class AlertDatabaseIntegrationTest {
    @Autowired ConsumptionService service;
    @Autowired AlertQueryService alerts;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void exactHourlyTotalAndFirstCrossingSurviveRedelivery() {
        UUID deviceId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        service.synchronizeDevice(new DeviceSyncEvent("DEVICE_CREATED", deviceId, "Meter",
                new BigDecimal("0.50"), owner, 1L));
        Instant hour = Instant.parse("2026-11-21T10:00:00Z");
        service.ingest(new EnergyMeasurementMessage(hour, deviceId, new BigDecimal("0.10")));
        service.ingest(new EnergyMeasurementMessage(hour.plusSeconds(600), deviceId, new BigDecimal("0.20")));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM overconsumption_alerts WHERE device_id = ?",
                Integer.class, deviceId));
        service.ingest(new EnergyMeasurementMessage(hour.plusSeconds(1200), deviceId, new BigDecimal("0.30")));
        service.ingest(new EnergyMeasurementMessage(hour.plusSeconds(1200), deviceId, new BigDecimal("0.30")));

        BigDecimal total = jdbc.queryForObject("""
                SELECT energy_kwh FROM hourly_consumption WHERE device_id = ? AND hour_start = ?
                """, BigDecimal.class, deviceId, Timestamp.from(hour));
        assertEquals(0, new BigDecimal("0.60").compareTo(total));
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM energy_readings WHERE device_id = ?",
                Integer.class, deviceId));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM overconsumption_alerts WHERE device_id = ?",
                Integer.class, deviceId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM overconsumption_alerts
                WHERE device_id = ? AND published_at IS NULL
                """, Integer.class, deviceId));
        assertEquals(0, new BigDecimal("0.60").compareTo(jdbc.queryForObject("""
                SELECT energy_kwh FROM overconsumption_alerts WHERE device_id = ?
                """, BigDecimal.class, deviceId)));

        var client = new UsernamePasswordAuthenticationToken(owner.toString(), "",
                List.of(new SimpleGrantedAuthority("ROLE_CLIENT")));
        assertEquals(1, alerts.recent(client).size());
        var stranger = new UsernamePasswordAuthenticationToken(UUID.randomUUID().toString(), "",
                List.of(new SimpleGrantedAuthority("ROLE_CLIENT")));
        assertEquals(0, alerts.recent(stranger).size());
    }

    @Test
    void concurrentReadingsAccumulateExactlyOnceInOneHour() throws Exception {
        UUID deviceId = UUID.randomUUID();
        service.synchronizeDevice(new DeviceSyncEvent("DEVICE_CREATED", deviceId, "Meter",
                new BigDecimal("0.50"), UUID.randomUUID(), 1L));
        Instant hour = Instant.parse("2026-11-21T11:00:00Z");
        var workers = Executors.newFixedThreadPool(6);
        var start = new CountDownLatch(1);
        var futures = new ArrayList<java.util.concurrent.Future<?>>();
        try {
            for (int i = 0; i < 12; i++) {
                Instant timestamp = hour.plusSeconds(i * 60L);
                futures.add(workers.submit(() -> {
                    start.await();
                    service.ingest(new EnergyMeasurementMessage(timestamp, deviceId, new BigDecimal("0.10")));
                    return null;
                }));
            }
            start.countDown();
            for (var future : futures) future.get(15, TimeUnit.SECONDS);
        } finally {
            workers.shutdownNow();
        }
        assertEquals(0, new BigDecimal("1.20").compareTo(jdbc.queryForObject("""
                SELECT energy_kwh FROM hourly_consumption WHERE device_id = ? AND hour_start = ?
                """, BigDecimal.class, deviceId, Timestamp.from(hour))));
        assertEquals(12, jdbc.queryForObject("SELECT count(*) FROM energy_readings WHERE device_id = ?",
                Integer.class, deviceId));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM overconsumption_alerts WHERE device_id = ?",
                Integer.class, deviceId));
    }
}
