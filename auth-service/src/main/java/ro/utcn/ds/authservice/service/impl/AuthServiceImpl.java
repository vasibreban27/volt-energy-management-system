package ro.utcn.ds.authservice.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    private final AuthAccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserServiceClient userServiceClient;
    private final PasswordEncoder passwordEncoder;
    private final AuthMapper authMapper;
    private final AuthHelper authHelper;
    private final AccountLifecycle lifecycle;

    @Override
    @Transactional
    public AuthUserResponse register(RegisterRequest request) {
        return authMapper.toAuthUserResponse(createLocalAccount(request.password(), () ->
                userServiceClient.createUser(authMapper.toCreateUserProfileRequest(request))));
    }

    @Override
    @Transactional
    public UserProfileResponse createAccount(CreateAccountRequest request, String administratorToken) {
        return createLocalAccount(request.password(), () -> userServiceClient.createUser(
                authMapper.toCreateUserProfileRequest(request), administratorToken));
    }

    private UserProfileResponse createLocalAccount(String password, Supplier<UserProfileResponse> createProfile) {
        authHelper.validatePasswordLength(password);
        String passwordHash = passwordEncoder.encode(password);
        UserProfileResponse profile = createProfile.get();
        try {
            lifecycle.requireCreatable(profile.id());
            accountRepository.saveAndFlush(authMapper.toLocalAuthAccount(profile.id(), passwordHash));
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
    @Transactional
    public Session login(LoginRequest request) {
        if (authHelper.isPasswordTooLong(request.password())) {
            throw unauthorized(ErrorMessages.INVALID_CREDENTIALS);
        }
        UserProfileResponse profile = userServiceClient.findByUsername(request.username());
        AuthAccount account = profile == null ? null
                : accountRepository.findByUserId(profile.id()).orElse(null);
        if (account == null || !account.isEnabled() || account.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw unauthorized(ErrorMessages.INVALID_CREDENTIALS);
        }
        return issueTokens(profile);
    }

    @Override
    @Transactional
    public Session issueTokens(UserProfileResponse profile) {
        AuthAccount account = authHelper.lockAccount(profile.id());
        return authHelper.createSession(account, profile, UUID.randomUUID());
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public Session refresh(String refreshToken) {
        RefreshToken token = authHelper.findAndLockToken(refreshToken);
        Instant now = Instant.now();
        if (token == null) {
            throw unauthorized(ErrorMessages.INVALID_REFRESH_TOKEN);
        }
        if (token.getRevokedAt() != null) {
            //the revocation must commit even though the request returns 401.
            refreshTokenRepository.revokeFamily(token.getFamilyId(), now);
            throw unauthorized(ErrorMessages.INVALID_REFRESH_TOKEN);
        }
        if (!token.getExpiresAt().isAfter(now) || !token.getAccount().isEnabled()) {
            throw unauthorized(ErrorMessages.INVALID_REFRESH_TOKEN);
        }
        UserProfileResponse profile = authHelper.getExistingProfile(token.getAccount().getUserId());
        token.setRevokedAt(now);
        return authHelper.createSession(token.getAccount(), profile, token.getFamilyId());
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        RefreshToken token = authHelper.findAndLockToken(refreshToken);
        if (token != null) {
            refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now());
        }
    }

    @Override
    @Transactional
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
