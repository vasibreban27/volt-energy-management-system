package ro.utcn.ds.deviceservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateDeviceRequest(

        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must not exceed 100 characters")
        String name,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address,

        @NotNull(message = "Maximum consumption is required")
        @Schema(description = "Maximum energy allowed in one hour, in kWh", example = "0.500")
        @Positive(message = "Maximum consumption must be greater than zero")
        @Digits(
                integer = 9,
                fraction = 3,
                message = "Maximum consumption must have at most 9 integer digits and 3 decimal places"
        )
        BigDecimal maxConsumption
) {
}
