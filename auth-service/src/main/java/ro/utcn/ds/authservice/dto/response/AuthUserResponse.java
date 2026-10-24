package ro.utcn.ds.authservice.dto.response;

import ro.utcn.ds.authservice.domain.enums.Role;

import java.util.UUID;

public record AuthUserResponse(
        UUID id,
        String username,
        String firstName,
        String lastName,
        String email,
        Role role
) {
}
