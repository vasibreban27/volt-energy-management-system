package ro.utcn.ds.deviceservice.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignDeviceRequest(

        @NotNull(message = "User ID is required")
        UUID userId
) {
}