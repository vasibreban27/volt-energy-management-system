package ro.utcn.ds.authservice.dto.request;

import ro.utcn.ds.authservice.domain.enums.Role;

public record CreateUserProfileRequest(
        String username,
        String firstName,
        String lastName,
        String email,
        Role role
) {
}
