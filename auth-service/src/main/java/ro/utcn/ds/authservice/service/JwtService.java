package ro.utcn.ds.authservice.service;

import io.jsonwebtoken.Claims;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;

/** Issues signed application JWTs and verifies their signature, issuer and expiry. */
public interface JwtService {

    /**
     * Creates an RS256 access token containing the profile ID, email and role.
     * @param profile the authenticated profile
     * @return the signed access token
     */
    String createAccessToken(UserProfileResponse profile);

    /**
     * Creates a short-lived token for internal profile and device cleanup calls.
     * @param audience the service that accepts the token, for example {@code user-service}
     * @return a signed token with the internal SERVICE authority, valid only for that audience
     */
    String createServiceToken(String audience);

    /**
     * Validates an application access token.
     * @param token the compact signed JWT
     * @return verified claims
     * @throws io.jsonwebtoken.JwtException if verification fails
     */
    Claims validateAccessToken(String token);

    /** @return the configured access-token lifetime in seconds */
    long getAccessTokenExpiresIn();
}
