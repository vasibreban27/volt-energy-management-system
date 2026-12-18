package ro.utcn.ds.authservice;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.repository.RefreshTokenRepository;
import ro.utcn.ds.authservice.service.JwtService;
import ro.utcn.ds.authservice.support.OAuthTestServer;
import ro.utcn.ds.authservice.support.PostgresTestConfiguration;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class AdminAccountIntegrationTest {

    private static final OAuthTestServer USERS = new OAuthTestServer();
    private static final UUID ADMIN_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String PASSWORD = "AccountPassword123!";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private AuthAccountRepository accounts;
    @Autowired private RefreshTokenRepository tokens;
    @Autowired private PasswordEncoder passwords;
    @Autowired private JwtService jwtService;
    private UserProfileResponse admin;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("clients.user-service.base-url", USERS::baseUrl);
    }

    @BeforeEach
    void setup() {
        tokens.deleteAllInBatch();
        accounts.deleteAllInBatch();
        USERS.reset();
        admin = profile(ADMIN_ID, "admin", Role.ADMIN);
        USERS.seedProfile(admin);
        AuthAccount account = new AuthAccount();
        account.setUserId(admin.id());
        account.setPasswordHash(passwords.encode(PASSWORD));
        account.setEnabled(true);
        accounts.saveAndFlush(account);
    }

    @AfterAll
    static void close() {
        USERS.close();
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void adminCreatesLoginReadyAccountAndKeepsOwnSession(Role role) throws Exception {
        Cookie session = login("admin");
        MvcResult created = create(session, accountBody("new-user", "new-user@example.ro", PASSWORD, role))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value(role.name()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty()).andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(cookie().doesNotExist("access_token")).andExpect(cookie().doesNotExist("refresh_token"))
                .andReturn();
        UUID id = UUID.fromString(mapper.readTree(created.getResponse().getContentAsString()).path("id").asString());
        AuthAccount account = accounts.findByUserId(id).orElseThrow();
        assertThat(account.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(passwords.matches(PASSWORD, account.getPasswordHash())).isTrue();
        assertThat(jwtService.validateAccessToken(login("new-user").getValue()).get("role")).isEqualTo(role.name());
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ADMIN_ID.toString()));
        assertThat(USERS.profileCount()).isEqualTo(2);
    }

    @Test
    void anonymousClientAndMissingCsrfCannotCreateAccounts() throws Exception {
        String body = accountBody("new-user", "new@example.ro", PASSWORD, Role.ADMIN);
        create(null, body).andExpect(status().isUnauthorized());
        Cookie client = new Cookie("access_token", jwtService.createAccessToken(profile(UUID.randomUUID(), "client", Role.CLIENT)));
        create(client, body).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/admin/users").cookie(login("admin"))
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        assertThat(accounts.count()).isEqualTo(1);
        assertThat(USERS.profileCount()).isEqualTo(1);
    }

    @Test
    void duplicateEmailAndUsernameKeep409AndDoNotCreateCredentials() throws Exception {
        Cookie session = login("admin");
        create(session, accountBody("another-user", "admin@example.ro", PASSWORD, Role.CLIENT))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errors.email").exists());
        create(session, accountBody("admin", "another@example.ro", PASSWORD, Role.CLIENT))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errors.username").exists());
        assertThat(accounts.count()).isEqualTo(1);
        assertThat(USERS.profileCount()).isEqualTo(1);
    }

    @Test
    void invalidAndMultibytePasswordsAreRejectedBeforeCreatingProfile() throws Exception {
        Cookie session = login("admin");
        create(session, accountBody("new-user", "new@example.ro", "short", Role.CLIENT))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
        create(session, accountBody("new-user", "new@example.ro", "ă".repeat(37), Role.CLIENT))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
        assertThat(accounts.count()).isEqualTo(1);
        assertThat(USERS.profileCount()).isEqualTo(1);
    }

    @Test
    void unavailableUserServiceDoesNotCreateCredentials() throws Exception {
        Cookie session = login("admin");
        USERS.usersUnavailable();
        create(session, accountBody("new-user", "new@example.ro", PASSWORD, Role.CLIENT))
                .andExpect(status().isServiceUnavailable());
        assertThat(accounts.count()).isEqualTo(1);
    }

    @Test
    void publicRegistrationCannotChooseAdminRole() throws Exception {
        Cookie csrf = csrf();
        mvc.perform(post("/api/auth/register").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(accountBody("public-user", "public@example.ro", PASSWORD, Role.ADMIN)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("CLIENT"));
    }

    @Test
    void gatewayChecksCurrentRoleAndAllowsPublicRefreshWithoutAccessToken() throws Exception {
        mvc.perform(get("/api/auth/authorize").header("X-Forwarded-Method", "GET")
                        .header("X-Forwarded-Uri", "/api/devices")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/authorize").header("X-Forwarded-Method", "POST")
                        .header("X-Forwarded-Uri", "/api/auth/refresh")).andExpect(status().isNoContent());
        Cookie session = login("admin");
        mvc.perform(get("/api/auth/authorize").cookie(session).header("X-Forwarded-Method", "GET")
                        .header("X-Forwarded-Uri", "/api/users?page=0")).andExpect(status().isNoContent());
        USERS.seedProfile(profile(ADMIN_ID, "admin", Role.CLIENT));
        // The demoted account's token still says ADMIN, so every route rejects it until the browser
        // refreshes and receives a CLIENT token.
        mvc.perform(get("/api/auth/authorize").cookie(session).header("X-Forwarded-Method", "GET")
                        .header("X-Forwarded-Uri", "/api/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/authorize").cookie(session).header("X-Forwarded-Method", "PUT")
                        .header("X-Forwarded-Uri", "/api/devices/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        Cookie demoted = login("admin");
        mvc.perform(get("/api/auth/authorize").cookie(demoted).header("X-Forwarded-Method", "GET")
                        .header("X-Forwarded-Uri", "/api/users")).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/authorize").cookie(demoted).header("X-Forwarded-Method", "GET")
                        .header("X-Forwarded-Uri", "/api/devices")).andExpect(status().isNoContent());
    }

    private org.springframework.test.web.servlet.ResultActions create(Cookie session, String body) throws Exception {
        Cookie csrf = csrf();
        var request = post("/api/auth/admin/users").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (session != null) request.cookie(session);
        return mvc.perform(request);
    }

    private Cookie login(String username) throws Exception {
        Cookie csrf = csrf();
        return mvc.perform(post("/api/auth/login").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("access_token");
    }

    private Cookie csrf() throws Exception {
        return mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    private String accountBody(String username, String email, String password, Role role) {
        return mapper.writeValueAsString(Map.of("username", username, "firstName", "Test", "lastName", "User",
                "email", email, "password", password, "role", role.name()));
    }

    private UserProfileResponse profile(UUID id, String username, Role role) {
        return new UserProfileResponse(id, username, "Test", "User", username + "@example.ro", role,
                Instant.now(), Instant.now());
    }
}
