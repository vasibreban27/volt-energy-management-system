package ro.utcn.ds.monitoringservice.dto.request;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
public record EnergyMeasurementMessage(Instant timestamp, UUID deviceId, BigDecimal measurementValue) {}
