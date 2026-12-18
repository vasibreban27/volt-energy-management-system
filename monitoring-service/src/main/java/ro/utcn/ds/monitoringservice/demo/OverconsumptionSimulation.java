package ro.utcn.ds.monitoringservice.demo;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ro.utcn.ds.monitoringservice.domain.MonitoredDevice;
import ro.utcn.ds.monitoringservice.repository.MonitoredDeviceRepository;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Demo helper for administrators: publishes one reading that pushes the current hour over the
 * device threshold. The reading enters the same pipeline as the simulator's readings
 * (central queue → load balancer → replica ingest queue), so the alert is produced and
 * delivered exactly as a real one would be.
 */
@Service
@Profile("messaging")
public class OverconsumptionSimulation {
    public record Result(UUID deviceId, BigDecimal energyKwh, BigDecimal thresholdKwh,
                         BigDecimal hourTotalBefore, boolean alreadyAlerted) {}

    private final MonitoredDeviceRepository devices;
    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;
    private final Clock clock;

    @Autowired
    public OverconsumptionSimulation(MonitoredDeviceRepository devices, JdbcTemplate jdbc,
                                     @Qualifier("alertRabbitTemplate") RabbitTemplate rabbit,
                                     JsonMapper mapper) {
        this(devices, jdbc, rabbit, mapper, Clock.systemUTC());
    }

    OverconsumptionSimulation(MonitoredDeviceRepository devices, JdbcTemplate jdbc, RabbitTemplate rabbit,
                              JsonMapper mapper, Clock clock) {
        this.devices = devices;
        this.jdbc = jdbc;
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.clock = clock;
    }

    public Result simulate(UUID deviceId) {
        MonitoredDevice device = devices.findById(deviceId).filter(MonitoredDevice::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found"));
        if (device.getUserId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Dispozitivul nu este asociat unui client, deci alerta nu ar avea destinatar.");
        }
        BigDecimal threshold = device.getMaxConsumption();
        if (threshold == null || threshold.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dispozitivul nu are un prag de consum valid.");
        }
        Instant now = clock.instant();
        Timestamp hourStart = Timestamp.from(now.truncatedTo(ChronoUnit.HOURS));
        BigDecimal before = jdbc.query(
                "SELECT energy_kwh FROM hourly_consumption WHERE device_id = ? AND hour_start = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : BigDecimal.ZERO, deviceId, hourStart);
        Boolean alerted = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM overconsumption_alerts WHERE device_id = ? AND hour_start = ?)",
                Boolean.class, deviceId, hourStart);
        BigDecimal value = readingAbove(threshold, before == null ? BigDecimal.ZERO : before);

        var reading = new LinkedHashMap<String, Object>();
        reading.put("timestamp", now.toEpochMilli());
        reading.put("device_id", deviceId.toString());
        reading.put("measurement_value", value);
        CorrelationData confirmation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.convertAndSend("meter.readings.exchange", "meter.readings",
                mapper.writeValueAsString(reading), confirmation);
        try {
            var confirm = confirmation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.isAck() || confirmation.getReturned() != null) throw new IllegalStateException("not routed");
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Citirea de test nu a putut fi trimisă în RabbitMQ.", exception);
        }
        return new Result(deviceId, value, threshold, before, Boolean.TRUE.equals(alerted));
    }

    /** The smallest round reading that takes the hour clearly over the threshold. */
    static BigDecimal readingAbove(BigDecimal threshold, BigDecimal hourTotal) {
        BigDecimal missing = threshold.subtract(hourTotal).max(BigDecimal.ZERO);
        BigDecimal margin = threshold.multiply(new BigDecimal("0.20")).max(new BigDecimal("0.100"));
        return missing.add(margin).setScale(3, RoundingMode.UP);
    }
}
