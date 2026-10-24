package ro.utcn.ds.authservice.dto.response;

public record AuthResponse(AuthUserResponse user, long expiresIn) {
}
