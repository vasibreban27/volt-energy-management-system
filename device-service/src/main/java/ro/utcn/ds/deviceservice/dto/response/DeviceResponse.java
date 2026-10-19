package ro.utcn.ds.deviceservice.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DeviceResponse(
        UUID id,
        String name,
        String description,
        String address,
        BigDecimal maxConsumption,
        UUID userId,
        Instant createdAt,
        Instant updatedAt
) {
}