package ro.utcn.ds.authservice.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import ro.utcn.ds.authservice.client.UserServiceClient;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.domain.RefreshToken;
import ro.utcn.ds.authservice.dto.request.LoginRequest;
import ro.utcn.ds.authservice.dto.request.CreateAccountRequest;
import ro.utcn.ds.authservice.dto.request.RegisterRequest;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.helper.AuthHelper;
import ro.utcn.ds.authservice.mapper.AuthMapper;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.repository.RefreshTokenRepository;
import ro.utcn.ds.authservice.service.AuthService;
import ro.utcn.ds.authservice.service.AccountLifecycle;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Local authentication. Remote calls to user-service and BCrypt hashing run outside database
 * transactions: holding a pooled connection (and row locks) while waiting on the network could
 * exhaust the pool and stall the gateway checks that every proxied request makes.
 * Database work runs in short {@link TransactionTemplate} blocks instead.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class AuthServiceImpl implements AuthService {

    private final AuthAccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserServiceClient userServiceClient;
    private final PasswordEncoder passwordEncoder;
    private final AuthMapper authMapper;
    private final AuthHelper authHelper;
    private final AccountLifecycle lifecycle;
    private final TransactionTemplate transactions;

    /** Hash checked for unknown usernames, so a failed login costs the same either way. */
    private volatile String dummyPasswordHash;

    @Override
    public AuthUserResponse register(RegisterRequest request) {
        return authMapper.toAuthUserResponse(createLocalAccount(request.password(), () ->
                userServiceClient.createUser(authMapper.toCreateUserProfileRequest(request))));
    }

    @Override
    public UserProfileResponse createAccount(CreateAccountRequest request, String administratorToken) {
        return createLocalAccount(request.password(), () -> userServiceClient.createUser(
                authMapper.toCreateUserProfileRequest(request), administratorToken));
    }

    private UserProfileResponse createLocalAccount(String password, Supplier<UserProfileResponse> createProfile) {
        authHelper.validatePasswordLength(password);
        String passwordHash = passwordEncoder.encode(password);
        UserProfileResponse profile = createProfile.get();
        try {
            transactions.executeWithoutResult(status -> {
                lifecycle.requireCreatable(profile.id());
                accountRepository.saveAndFlush(authMapper.toLocalAuthAccount(profile.id(), passwordHash));
            });
        } catch (RuntimeException exception) {
            try {
                userServiceClient.deleteUser(profile.id());
            } catch (RuntimeException cleanupException) {
                log.error("Account profile cleanup failed: userId={}", profile.id());
            }
            throw exception;
        }
        log.info("Created local account: userId={}", profile.id());
        return profile;
    }

    @Override
    public Session login(LoginRequest request) {
        if (authHelper.isPasswordTooLong(request.password())) {
            throw unauthorized(ErrorMessages.INVALID_CREDENTIALS);
        }
        UserProfileResponse profile = userServiceClient.findByUsername(request.username());
        AuthAccount account = profile == null ? null
                : accountRepository.findByUserId(profile.id()).orElse(null);
        boolean usable = account != null && account.isEnabled() && account.getPasswordHash() != null;
        // Always run one BCrypt comparison so response time does not reveal whether the username exists.
        boolean matches = passwordEncoder.matches(request.password(),
                usable ? account.getPasswordHash() : dummyPasswordHash());
        if (!usable || !matches) {
            throw unauthorized(ErrorMessages.INVALID_CREDENTIALS);
        }
        return issueTokens(profile);
    }

    private String dummyPasswordHash() {
        String hash = dummyPasswordHash;
        if (hash == null) {
            hash = passwordEncoder.encode(UUID.randomUUID().toString());
            dummyPasswordHash = hash;
        }
        return hash;
    }

    /** Joins the caller's transaction (Google sign-in creates the account in the same one). */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public Session issueTokens(UserProfileResponse profile) {
        return transactions.execute(status -> {
            AuthAccount account = authHelper.lockAccount(profile.id());
            return authHelper.createSession(account, profile, UUID.randomUUID());
        });
    }

    @Override
    public Session refresh(String refreshToken) {
        // 1. Check the token in a short transaction. Reuse of a rotated token revokes its whole
        //    family, and that revocation commits even though the request then returns 401.
        UUID userId = transactions.execute(status -> refreshableUserId(refreshToken));
        if (userId == null) throw unauthorized(ErrorMessages.INVALID_REFRESH_TOKEN);
        // 2. Load the profile without holding locks or a connection.
        UserProfileResponse profile = authHelper.getExistingProfile(userId);
        // 3. Rotate the token. Re-check it, because a concurrent request may have rotated it meanwhile.
        Session session = transactions.execute(status -> {
            if (refreshableUserId(refreshToken) == null) return null;
            RefreshToken token = authHelper.findAndLockToken(refreshToken);
            token.setRevokedAt(Instant.now());
            return authHelper.createSession(token.getAccount(), profile, token.getFamilyId());
        });
        if (session == null) throw unauthorized(ErrorMessages.INVALID_REFRESH_TOKEN);
        return session;
    }

    /** Locks the token and returns its user when it may be rotated, otherwise {@code null}. */
    private UUID refreshableUserId(String refreshToken) {
        RefreshToken token = authHelper.findAndLockToken(refreshToken);
        Instant now = Instant.now();
        if (token == null) return null;
        if (token.getRevokedAt() != null) {
            refreshTokenRepository.revokeFamily(token.getFamilyId(), now);
            return null;
        }
        if (!token.getExpiresAt().isAfter(now) || !token.getAccount().isEnabled()) return null;
        return token.getAccount().getUserId();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void logout(String refreshToken) {
        RefreshToken token = authHelper.findAndLockToken(refreshToken);
        if (token != null) {
            refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now());
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void logoutAll(UUID userId) {
        AuthAccount account = authHelper.lockAccount(userId);
        refreshTokenRepository.revokeAllByAccountId(account.getId(), Instant.now());
    }

    @Override
    public AuthUserResponse getCurrentUser(UUID userId) {
        AuthAccount account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> unauthorized(ErrorMessages.UNAUTHORIZED));
        if (!account.isEnabled()) {
            throw unauthorized(ErrorMessages.UNAUTHORIZED);
        }
        return authMapper.toAuthUserResponse(authHelper.getExistingProfile(userId));
    }

    private BusinessException unauthorized(String message) {
        return new BusinessException(message, HttpStatus.UNAUTHORIZED);
    }
}
