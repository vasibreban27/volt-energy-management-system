package ro.utcn.ds.monitoringservice.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ro.utcn.ds.monitoringservice.domain.HourlyConsumption;
import ro.utcn.ds.monitoringservice.domain.MonitoredDevice;
import ro.utcn.ds.monitoringservice.dto.request.DeviceSyncEvent;
import ro.utcn.ds.monitoringservice.dto.request.EnergyMeasurementMessage;
import ro.utcn.ds.monitoringservice.dto.response.DailyConsumptionResponse;
import ro.utcn.ds.monitoringservice.dto.response.HourlyConsumptionResponse;
import ro.utcn.ds.monitoringservice.repository.HourlyConsumptionRepository;
import ro.utcn.ds.monitoringservice.repository.MonitoredDeviceRepository;
import ro.utcn.ds.monitoringservice.security.MonitoringAccess;
import ro.utcn.ds.monitoringservice.service.ConsumptionService;
import ro.utcn.ds.monitoringservice.messaging.publisher.AlertCreated;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ConsumptionServiceImpl implements ConsumptionService {
    private final MonitoredDeviceRepository devices;
    private final HourlyConsumptionRepository hours;
    private final JdbcTemplate jdbc;
    private final MonitoringAccess access;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional
    public void ingest(EnergyMeasurementMessage message) {
        if (message.deviceId() == null || message.timestamp() == null ||
                message.measurementValue() == null || message.measurementValue().signum() < 0) {
            throw new IllegalArgumentException("Invalid measurement");
        }
        MonitoredDevice device = devices.findById(message.deviceId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown device " + message.deviceId() +
                        ". Synchronize device before ingesting measurements."));
        if (!device.isActive()) {
            throw new IllegalArgumentException("Deleted device " + device.getId());
        }
        // A unique constraint makes redelivery idempotent even with multiple consumers.
        int inserted = jdbc.update("""
                INSERT INTO energy_readings (id, device_id, measured_at, energy_kwh)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (device_id, measured_at) DO NOTHING
                """, UUID.randomUUID(), device.getId(),
                java.sql.Timestamp.from(message.timestamp()), message.measurementValue());
        if (inserted == 0) return;
        Instant hourStart = message.timestamp().truncatedTo(ChronoUnit.HOURS);
        // The reading and its aggregate commit together. The upsert also serializes
        // concurrent readings for the same device and hour at PostgreSQL level.
        jdbc.update("""
                INSERT INTO hourly_consumption (id, device_id, hour_start, energy_kwh)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (device_id, hour_start)
                DO UPDATE SET energy_kwh = hourly_consumption.energy_kwh + EXCLUDED.energy_kwh
                """, UUID.randomUUID(), device.getId(),
                java.sql.Timestamp.from(hourStart), message.measurementValue());

        BigDecimal total = jdbc.queryForObject("""
                SELECT energy_kwh FROM hourly_consumption
                WHERE device_id = ? AND hour_start = ?
                """, BigDecimal.class, device.getId(), java.sql.Timestamp.from(hourStart));
        if (total != null && device.getUserId() != null && device.getMaxConsumption() != null
                && total.compareTo(device.getMaxConsumption()) > 0) {
            // The unique key permits only the first crossing to create an alert.
            // The publisher reads this row after the measurement transaction commits.
            int alertInserted = jdbc.update("""
                    INSERT INTO overconsumption_alerts
                        (id, device_id, user_id, hour_start, energy_kwh, threshold_kwh)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (device_id, hour_start) DO NOTHING
                    """, UUID.randomUUID(), device.getId(), device.getUserId(),
                    java.sql.Timestamp.from(hourStart), total, device.getMaxConsumption());
            if (alertInserted == 1) events.publishEvent(new AlertCreated(device.getId(), hourStart));
        }
    }

    @Override
    @Transactional
    public void synchronizeDevice(DeviceSyncEvent event) {
        if (event.deviceId() == null || event.eventType() == null) {
            throw new IllegalArgumentException("Invalid device synchronization event");
        }
        String action = event.eventType().replace('.', '_').toUpperCase(Locale.ROOT);
        if (!Set.of("DEVICE_CREATED", "DEVICE_UPDATED", "DEVICE_DELETED", "DEVICE_ASSIGNED", "DEVICE_UNASSIGNED").contains(action)) {
            return;
        }
        if (event.eventId() != null && event.eventId() < 0) {
            throw new IllegalArgumentException("Invalid event id");
        }
        // Every event is a complete device snapshot. The outbox sequence prevents
        // delayed deliveries from restoring an old owner or a deleted device.
        jdbc.update("""
                INSERT INTO monitored_devices
                    (id, name, max_consumption, user_id, active, updated_at, last_event_id)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?)
                ON CONFLICT (id) DO UPDATE SET
                    name = EXCLUDED.name,
                    max_consumption = EXCLUDED.max_consumption,
                    user_id = EXCLUDED.user_id,
                    active = EXCLUDED.active,
                    updated_at = CURRENT_TIMESTAMP,
                    last_event_id = EXCLUDED.last_event_id
                WHERE monitored_devices.last_event_id <= EXCLUDED.last_event_id
                """, event.deviceId(), event.name(), event.maxConsumption(), event.userId(),
                !action.equals("DEVICE_DELETED"), event.eventId() == null ? 0L : event.eventId());
    }

    @Override @Transactional(readOnly = true)
    public DailyConsumptionResponse daily(UUID deviceId, LocalDate date) {
        MonitoredDevice device = devices.findById(deviceId).filter(MonitoredDevice::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found"));
        access.requireCanRead(device);
        Instant from = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Map<Integer, BigDecimal> totals = new HashMap<>();
        for (HourlyConsumption h : hours.findByDevice_IdAndHourStartGreaterThanEqualAndHourStartLessThanOrderByHourStartAsc(deviceId, from, to)) {
            totals.put(h.getHourStart().atOffset(ZoneOffset.UTC).getHour(), h.getEnergyKwh());
        }
        List<HourlyConsumptionResponse> response = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            response.add(new HourlyConsumptionResponse(hour, totals.get(hour))); // null means missing data
        }
        return new DailyConsumptionResponse(deviceId, date, response);
    }
}
