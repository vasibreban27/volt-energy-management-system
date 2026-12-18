package ro.utcn.ds.authservice.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import ro.utcn.ds.authservice.client.UserServiceClient;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.request.CreateAccountRequest;
import ro.utcn.ds.authservice.dto.request.CreateUserProfileRequest;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.helper.AuthHelper;
import ro.utcn.ds.authservice.mapper.AuthMapper;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.repository.RefreshTokenRepository;
import ro.utcn.ds.authservice.service.impl.AuthServiceImpl;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthAccountCreationTest {

    @Mock private AuthAccountRepository accounts;
    @Mock private RefreshTokenRepository refreshTokens;
    @Mock private UserServiceClient users;
    @Mock private PasswordEncoder passwords;
    @Mock private AuthMapper mapper;
    @Mock private AuthHelper helper;
    @Mock private AccountLifecycle lifecycle;
    @InjectMocks private AuthServiceImpl service;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void credentialFailureCompensatesProfileAndPreservesOriginalError(boolean cleanupFails) {
        var request = new CreateAccountRequest("new-user", "Test", "User", "new@example.ro", Role.ADMIN, "Password123!");
        var profileRequest = new CreateUserProfileRequest("new-user", "Test", "User", "new@example.ro", Role.ADMIN);
        var profile = new UserProfileResponse(UUID.randomUUID(), "new-user", "Test", "User", "new@example.ro",
                Role.ADMIN, Instant.now(), Instant.now());
        var account = new AuthAccount();
        var failure = new DataIntegrityViolationException("Credential write failed");
        when(passwords.encode(request.password())).thenReturn("bcrypt-hash");
        when(mapper.toCreateUserProfileRequest(request)).thenReturn(profileRequest);
        when(users.createUser(profileRequest, "admin-token")).thenReturn(profile);
        when(mapper.toLocalAuthAccount(profile.id(), "bcrypt-hash")).thenReturn(account);
        when(accounts.saveAndFlush(account)).thenThrow(failure);
        if (cleanupFails) doThrow(new IllegalStateException("Unavailable")).when(users).deleteUser(profile.id());

        assertThatThrownBy(() -> service.createAccount(request, "admin-token")).isSameAs(failure);
        verify(users).deleteUser(profile.id());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void requestLoggingCannotExposePassword() {
        var request = new CreateAccountRequest("user", "Test", "User", "new@example.ro", Role.CLIENT, "SecretPassword123!");
        org.assertj.core.api.Assertions.assertThat(request.toString()).doesNotContain(request.password());
    }
}
