package ro.utcn.ds.authservice.service;

import ro.utcn.ds.authservice.dto.request.LoginRequest;
import ro.utcn.ds.authservice.dto.request.CreateAccountRequest;
import ro.utcn.ds.authservice.dto.request.RegisterRequest;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;

import java.util.UUID;

/** Provides local authentication and provider-independent session management. */
public interface AuthService {

    /**
     * Creates a CLIENT profile and BCrypt credentials for a local account.
     * @param request validated registration data
     * @return the created profile without credentials
     */
    AuthUserResponse register(RegisterRequest request);

    UserProfileResponse createAccount(CreateAccountRequest request, String administratorToken);

    /**
     * Verifies local credentials and creates a new refresh-token family.
     * @param request validated login credentials
     * @return the authenticated session
     */
    Session login(LoginRequest request);

    /**
     * Issues the same application session for any supported identity provider.
     * The caller must have authenticated the profile's owner beforehand.
     * @param profile the authenticated user's current profile
     * @return a new access token and an opaque refresh token
     */
    Session issueTokens(UserProfileResponse profile);

    /**
     * Rotates a valid refresh token; reuse revokes its entire token family.
     * @param refreshToken the raw refresh token from the session cookie
     * @return the replacement session
     */
    Session refresh(String refreshToken);

    /**
     * Revokes the supplied session's refresh-token family, if it exists.
     * @param refreshToken the raw refresh token, possibly absent
     */
    void logout(String refreshToken);

    /**
     * Revokes every refresh token belonging to the authenticated user.
     * @param userId the authenticated profile identifier
     */
    void logoutAll(UUID userId);

    /**
     * Retrieves the authenticated user's current profile.
     * @param userId the authenticated profile identifier
     * @return the profile without credentials
     */
    AuthUserResponse getCurrentUser(UUID userId);

    /** Internal result; raw tokens are delivered exclusively through HttpOnly cookies. */
    record Session(AuthUserResponse user, String accessToken, String refreshToken, long expiresIn) {
        @Override
        public String toString() {
            return "Session[tokens=REDACTED]";
        }
    }
}
