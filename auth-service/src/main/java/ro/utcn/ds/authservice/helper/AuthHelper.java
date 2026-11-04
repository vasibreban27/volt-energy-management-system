package ro.utcn.ds.authservice.helper;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import ro.utcn.ds.authservice.client.UserServiceClient;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.domain.RefreshToken;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.mapper.AuthMapper;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.repository.RefreshTokenRepository;
import ro.utcn.ds.authservice.service.AuthService.Session;
import ro.utcn.ds.authservice.service.JwtService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Supports authentication with session creation, account lookup and credential validation.
 * Persistence operations participate in the calling AuthService transaction.
 */
@Component
@RequiredArgsConstructor
public class AuthHelper {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_PASSWORD_BYTES = 72;

    private final AuthAccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserServiceClient userServiceClient;
    private final AuthMapper authMapper;
    private final JwtService jwtService;

    @Value("${app.jwt.refresh-token-ttl}")
    private Duration refreshTokenTtl;

    @PostConstruct
    void validateConfiguration() {
        if (refreshTokenTtl.isZero() || refreshTokenTtl.isNegative()) {
            throw new IllegalArgumentException("Refresh-token lifetime must be positive.");
        }
    }

    /**
     * Persists a refresh-token hash and issues the corresponding access JWT.
     * @param account the locked account owning the session
     * @param profile the current authenticated profile
     * @param familyId the new or existing refresh-token family
     * @return the session containing raw tokens for cookie delivery
     */
    public Session createSession(AuthAccount account, UserProfileResponse profile, UUID familyId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken token = new RefreshToken();
        token.setAccount(account);
        token.setTokenHash(hash(rawToken));
        token.setFamilyId(familyId);
        token.setExpiresAt(Instant.now().plus(refreshTokenTtl));
        String accessToken = jwtService.createAccessToken(profile);
        refreshTokenRepository.save(token);
        return new Session(authMapper.toAuthUserResponse(profile), accessToken,
                rawToken, jwtService.getAccessTokenExpiresIn());
    }

    /**
     * Locks the account before its refresh token, matching logout-all's lock order.
     * Must be called inside a writable transaction.
     * @param rawToken the raw refresh cookie, possibly absent
     * @return the locked token, or null if it cannot be found
     */
    public RefreshToken findAndLockToken(String rawToken) {
        if (rawToken == null || rawToken.length() != 43) {
            return null;
        }
        String tokenHash = hash(rawToken);
        UUID accountId = refreshTokenRepository.findAccountIdByTokenHash(tokenHash).orElse(null);
        if (accountId == null) {
            return null;
        }
        accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> unauthorized(ErrorMessages.INVALID_REFRESH_TOKEN));
        return refreshTokenRepository.findByTokenHashForUpdate(tokenHash).orElse(null);
    }

    /**
     * Locks an enabled account for session issuance or revocation.
     * @param userId the profile identifier
     * @return the locked account
     * @throws BusinessException if the account is absent or disabled
     */
    public AuthAccount lockAccount(UUID userId) {
        AuthAccount account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> unauthorized(ErrorMessages.UNAUTHORIZED));
        if (!account.isEnabled()) {
            throw unauthorized(ErrorMessages.UNAUTHORIZED);
        }
        return account;
    }

    /**
     * Resolves the current profile and treats deleted users as unauthenticated.
     * @param userId the authenticated profile identifier
     * @return the existing profile
     * @throws BusinessException if the profile is missing or user-service is unavailable
     */
    public UserProfileResponse getExistingProfile(UUID userId) {
        try {
            return userServiceClient.getUser(userId);
        } catch (BusinessException exception) {
            if (exception.getStatus() == HttpStatus.NOT_FOUND) {
                throw unauthorized(ErrorMessages.UNAUTHORIZED);
            }
            throw exception;
        }
    }

    /**
     * Rejects registration passwords exceeding BCrypt's byte limit.
     * @param password the validated, non-null registration password
     * @throws BusinessException if the UTF-8 representation exceeds 72 bytes
     */
    public void validatePasswordLength(String password) {
        if (isPasswordTooLong(password)) {
            throw new BusinessException(ErrorMessages.PASSWORD_TOO_LONG, HttpStatus.BAD_REQUEST,
                    java.util.Map.of("password", ErrorMessages.PASSWORD_TOO_LONG));
        }
    }

    /**
     * Checks the UTF-8 byte limit before invoking BCrypt.
     * @param password the validated, non-null password
     * @return whether the password exceeds BCrypt's 72-byte limit
     */
    public boolean isPasswordTooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private BusinessException unauthorized(String message) {
        return new BusinessException(message, HttpStatus.UNAUTHORIZED);
    }
}
