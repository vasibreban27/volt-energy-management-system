package ro.utcn.ds.authservice.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import ro.utcn.ds.authservice.domain.enums.Role;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserProfileResponse(
        UUID id,
        String username,
        String firstName,
        String lastName,
        String email,
        Role role,
        Instant createdAt,
        Instant updatedAt
) {
}
