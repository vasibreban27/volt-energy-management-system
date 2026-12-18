package ro.utcn.ds.monitoringservice.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OverconsumptionAlertResponse(UUID id, UUID deviceId, Instant hourStart,
                                           BigDecimal energyKwh, BigDecimal thresholdKwh,
                                           Instant createdAt) {}
