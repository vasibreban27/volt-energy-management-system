package ro.utcn.ds.authservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.utcn.ds.authservice.client.DeviceServiceClient;
import ro.utcn.ds.authservice.client.UserServiceClient;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.domain.RefreshToken;
import ro.utcn.ds.authservice.domain.enums.DeletionStep;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.repository.*;
import ro.utcn.ds.authservice.service.AccountDeletionProcessor;
import ro.utcn.ds.authservice.service.AccountDeletionService;
import ro.utcn.ds.authservice.service.JwtService;
import ro.utcn.ds.authservice.support.PostgresTestConfiguration;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class AccountDeletionIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private AccountDeletionService service;
    @Autowired private AccountDeletionProcessor processor;
    @Autowired private AccountDeletionRepository deletions;
    @Autowired private AuthAccountRepository accounts;
    @Autowired private RefreshTokenRepository tokens;
    @Autowired private JwtService jwt;
    @MockitoBean private DeviceServiceClient devices;
    @MockitoBean private UserServiceClient users;
    private UUID adminId;
    private UUID userId;
    private String administrator;

    @BeforeEach
    void prepare() {
        deletions.deleteAllInBatch();
        tokens.deleteAllInBatch();
        accounts.deleteAllInBatch();
        adminId = UUID.randomUUID();
        userId = UUID.randomUUID();
        account(adminId);
        account(userId);
        var profile = profile(adminId, Role.ADMIN);
        when(users.getUser(adminId)).thenReturn(profile);
        administrator = "Bearer " + jwt.createAccessToken(profile);
    }

    @Test
    void acceptanceBlocksAccountRevokesSessionsAndFinishesAllCleanup() throws Exception {
        var account = accounts.findByUserId(userId).orElseThrow();
        var token = new RefreshToken();
        token.setAccount(account);
        token.setTokenHash("a".repeat(64));
        token.setFamilyId(UUID.randomUUID());
        token.setExpiresAt(Instant.now().plusSeconds(3600));
        tokens.saveAndFlush(token);

        request(userId);
        assertThat(accounts.findByUserId(userId).orElseThrow().isEnabled()).isFalse();
        assertThat(tokens.findById(token.getId()).orElseThrow().getRevokedAt()).isNotNull();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + jwt.createAccessToken(profile(userId, Role.CLIENT))))
                .andExpect(status().isUnauthorized());
        assertThat(processor.processNext()).isTrue();
        assertThat(service.get(userId).step()).isEqualTo(DeletionStep.COMPLETED);
        assertThat(accounts.findByUserId(userId)).isEmpty();
        assertThat(tokens.findById(token.getId())).isEmpty();
        var order = inOrder(devices, users);
        order.verify(devices).releaseDevices(userId);
        order.verify(users).deleteUser(userId);
        mvc.perform(delete("/api/auth/admin/users/{id}", userId).with(csrf()).header("Authorization", administrator))
                .andExpect(status().isOk()).andExpect(jsonPath("$.step").value("COMPLETED"));
        assertThat(processor.processNext()).isFalse();
        assertThat(deletions.count()).isEqualTo(1);
    }

    @Test
    void deviceFailurePersistsRetryAndDoesNotDeleteProfile() throws Exception {
        doThrow(new IllegalStateException("offline")).when(devices).releaseDevices(userId);
        request(userId);
        processor.processNext();
        var pending = service.get(userId);
        assertThat(pending.step()).isEqualTo(DeletionStep.DEVICES);
        assertThat(pending.attempts()).isEqualTo(1);
        assertThat(pending.lastError()).isEqualTo("DEVICES_CLEANUP_FAILED");
        assertThat(pending.nextAttemptAt()).isAfter(Instant.now());
        assertThat(processor.processNext()).isFalse();
        verify(users, never()).deleteUser(any());
        assertThat(accounts.findByUserId(userId).orElseThrow().isEnabled()).isFalse();

        doNothing().when(devices).releaseDevices(userId);
        makeDue();
        processor.processNext();
        assertThat(service.get(userId).step()).isEqualTo(DeletionStep.COMPLETED);
        assertThat(service.get(userId).attempts()).isEqualTo(2);
    }

    @Test
    void profileFailureResumesAtSavedStepWithoutRepeatingDeviceCleanup() throws Exception {
        doThrow(new BusinessException("offline", HttpStatus.SERVICE_UNAVAILABLE)).when(users).deleteUser(userId);
        request(userId);
        processor.processNext();
        assertThat(service.get(userId).step()).isEqualTo(DeletionStep.PROFILE);
        assertThat(accounts.existsByUserId(userId)).isTrue();
        doNothing().when(users).deleteUser(userId);
        makeDue();
        processor.processNext();
        verify(devices, times(1)).releaseDevices(userId);
        verify(users, times(2)).deleteUser(userId);
        assertThat(service.get(userId).completedAt()).isNotNull();
    }

    @Test
    void repeatedRequestsAndProfilesWithoutCredentialsAreSafe() {
        UUID profileOnly = UUID.randomUUID();
        service.request(profileOnly);
        service.request(profileOnly);
        assertThat(deletions.count()).isEqualTo(1);
        processor.processNext();
        assertThat(service.get(profileOnly).step()).isEqualTo(DeletionStep.COMPLETED);
    }

    @Test
    void googleOnlyAccountIsAlsoRemoved() {
        var account = accounts.findByUserId(userId).orElseThrow();
        account.setPasswordHash(null);
        account.setGoogleSubject("test-google-subject");
        accounts.saveAndFlush(account);
        service.request(userId);
        processor.processNext();
        assertThat(accounts.findByGoogleSubject("test-google-subject")).isEmpty();
    }

    @Test
    void clientAnonymousAndMissingCsrfCannotQueueDeletion() throws Exception {
        mvc.perform(delete("/api/auth/admin/users/{id}", userId).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/auth/admin/users/{id}", userId).with(csrf())
                        .header("Authorization", "Bearer " + jwt.createAccessToken(profile(userId, Role.CLIENT))))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/auth/admin/users/{id}", userId).header("Authorization", administrator))
                .andExpect(status().isForbidden());
        assertThat(deletions.count()).isZero();
    }

    @Test
    void selfDeletionClearsCookiesAndSurvivesTheAdministratorSession() throws Exception {
        mvc.perform(delete("/api/auth/admin/users/{id}", adminId).with(csrf()).header("Authorization", administrator))
                .andExpect(status().isAccepted()).andExpect(header().exists("Set-Cookie"));
        processor.processNext();
        assertThat(accounts.findByUserId(adminId)).isEmpty();
    }

    private void request(UUID id) throws Exception {
        mvc.perform(delete("/api/auth/admin/users/{id}", id).with(csrf()).header("Authorization", administrator))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.step").value("DEVICES"));
    }

    private void makeDue() {
        var deletion = deletions.findById(userId).orElseThrow();
        deletion.setNextAttemptAt(Instant.now().minusSeconds(1));
        deletions.saveAndFlush(deletion);
    }

    private void account(UUID id) {
        var account = new AuthAccount();
        account.setUserId(id);
        account.setPasswordHash("test-hash");
        account.setEnabled(true);
        accounts.saveAndFlush(account);
    }

    private UserProfileResponse profile(UUID id, Role role) {
        return new UserProfileResponse(id, "test-user", "Test", "User", "test@example.com", role, Instant.now(), Instant.now());
    }
}
