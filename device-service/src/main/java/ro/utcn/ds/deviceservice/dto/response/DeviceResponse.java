package ro.utcn.ds.deviceservice.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DeviceResponse(
        UUID id,
        String name,
        String description,
        String address,
        @Schema(description = "Maximum energy allowed in one hour, in kWh", example = "0.500")
        BigDecimal maxConsumption,
        UUID userId,
        Instant createdAt,
        Instant updatedAt
) {
}
