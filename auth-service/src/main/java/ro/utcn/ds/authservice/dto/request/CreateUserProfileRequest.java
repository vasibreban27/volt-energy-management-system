package ro.utcn.ds.authservice.dto.request;

import ro.utcn.ds.authservice.domain.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUserProfileRequest(
        @NotBlank @Size(min = 3, max = 50)
        String username,
        @NotBlank @Size(max = 100)
        String firstName,
        @NotBlank @Size(max = 100)
        String lastName,
        @NotBlank @Email @Size(max = 255)
        String email,
        @NotNull
        Role role
) {
}
