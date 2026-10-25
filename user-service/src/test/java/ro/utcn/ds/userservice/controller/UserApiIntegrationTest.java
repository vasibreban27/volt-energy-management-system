package ro.utcn.ds.userservice.controller;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import ro.utcn.ds.userservice.domain.User;
import ro.utcn.ds.userservice.domain.enums.Role;
import ro.utcn.ds.userservice.exception.ErrorMessages;
import ro.utcn.ds.userservice.repository.UserRepository;
import ro.utcn.ds.userservice.support.PostgresTestConfiguration;

import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@WithMockUser(roles = "ADMIN")
class UserApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        userRepository.deleteAllInBatch();
    }

    @Test
    void userLifecyclePersistsChangesAndReturnsCorrectHttpResponses()
            throws Exception {

        mockMvc.perform(post("/api/users").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileBody(
                                "vasile",
                                "vasile@example.com",
                                "Vasile",
                                "CLIENT"
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.username").value("vasile"))
                .andExpect(jsonPath("$.firstName").value("Vasile"))
                .andExpect(jsonPath("$.lastName").value("Breban"))
                .andExpect(jsonPath("$.email").value("vasile@example.com"))
                .andExpect(jsonPath("$.role").value("CLIENT"));

        assertThat(userRepository.count()).isEqualTo(1L);

        User created = userRepository.findAll().getFirst();
        UUID id = created.getId();
        Instant createdAt = created.getCreatedAt();

        assertThat(createdAt).isNotNull();
        assertThat(created.getUpdatedAt()).isNotNull();

        mockMvc.perform(get("/api/users/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.email").value("vasile@example.com"));

        // Keeping this user's own username and email must be allowed.
        mockMvc.perform(put("/api/users/{id}", id).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileBody(
                                "vasile",
                                "vasile@example.com",
                                "Updated",
                                "ADMIN"
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.firstName").value("Updated"))
                .andExpect(jsonPath("$.role").value("ADMIN"));

        User updated = userRepository.findById(id).orElseThrow();

        assertThat(updated.getFirstName()).isEqualTo("Updated");
        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(updated.getCreatedAt()).isEqualTo(createdAt);

        saveUser("zeta", "zeta@example.com");

        mockMvc.perform(get("/api/users")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "username,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].firstName").value("Updated"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(delete("/api/users/{id}", id).with(csrf()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(userRepository.findById(id)).isEmpty();
        assertThat(userRepository.count()).isEqualTo(1L);

        mockMvc.perform(get("/api/users/{id}", id))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest(name = "POST duplicate {0} returns 409")
    @ValueSource(strings = {"username", "email"})
    void duplicateCreateReturnsConflictWithoutInsertingAUser(String field)
            throws Exception {

        User existing = saveUser("existing", "existing@example.com");

        String username = field.equals("username")
                ? "existing"
                : "another";

        String email = field.equals("email")
                ? "existing@example.com"
                : "another@example.com";

        String expectedMessage = field.equals("username")
                ? ErrorMessages.USERNAME_ALREADY_EXISTS
                : ErrorMessages.EMAIL_ALREADY_EXISTS;

        mockMvc.perform(post("/api/users").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileBody(
                                username,
                                email,
                                "Vasile",
                                "CLIENT"
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(expectedMessage));

        assertThat(userRepository.count()).isEqualTo(1L);

        User unchanged = userRepository.findById(existing.getId())
                .orElseThrow();

        assertThat(unchanged.getUsername()).isEqualTo("existing");
    }

    @Test
    void invalidCreateReturnsFieldErrorsAndInsertsNoUser()
            throws Exception {

        mockMvc.perform(post("/api/users").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileBody(
                                "",
                                "invalid-email",
                                "Vasile",
                                "CLIENT"
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/users"))
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.email").exists());

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void conflictingUpdateLeavesTheStoredProfileUnchanged()
            throws Exception {

        User target = saveUser("target", "target@example.com");
        saveUser("other", "other@example.com");

        mockMvc.perform(put("/api/users/{id}", target.getId()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileBody(
                                "target",
                                "other@example.com",
                                "Changed",
                                "ADMIN"
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value(ErrorMessages.EMAIL_ALREADY_EXISTS));

        User unchanged = userRepository.findById(target.getId())
                .orElseThrow();

        assertThat(unchanged.getFirstName()).isEqualTo("Vasile");
        assertThat(unchanged.getEmail()).isEqualTo("target@example.com");
        assertThat(unchanged.getRole()).isEqualTo(Role.CLIENT);
        assertThat(unchanged.getUpdatedAt()).isEqualTo(target.getUpdatedAt());
        assertThat(userRepository.count()).isEqualTo(2L);
    }

    @ParameterizedTest(name = "GET users rejects {0}={1}")
    @CsvSource({
            "size,101",
            "sort,'id,asc'"
    })
    void invalidPaginationReturnsBadRequest(
            String parameter,
            String value
    ) throws Exception {

        mockMvc.perform(get("/api/users")
                        .param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void missingUserReturnsTheCustomNotFoundError() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/api/users/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message")
                        .value(ErrorMessages.USER_NOT_FOUND.formatted(id)))
                .andExpect(jsonPath("$.path").value("/api/users/" + id))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.type").doesNotExist());
    }

    @Test
    @WithAnonymousUser
    void internalEmailLookupAcceptsServiceJwtAndIgnoresEmailCase() throws Exception {
        User profile = saveUser("google-profile", "Google.User@example.com");
        String token = signedToken("SERVICE", "service", "auth-service", 60);
        mockMvc.perform(get("/api/users/by-email").param("email", "google.user@EXAMPLE.com")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(profile.getId().toString()));
        mockMvc.perform(get("/api/users/by-email").param("email", "missing@example.com")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/by-email").param("email", profile.getEmail()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithAnonymousUser
    void userAccessCookieWorksButCannotUseInternalLookupOrAdminListing() throws Exception {
        User profile = saveUser("google-client", "client@example.com");
        var cookie = new jakarta.servlet.http.Cookie("access_token",
                signedToken("CLIENT", "access", profile.getId().toString(), 60));
        mockMvc.perform(get("/api/users/{id}", profile.getId()).cookie(cookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/users/by-email").param("email", profile.getEmail()).cookie(cookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users").cookie(cookie)).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void internalServiceCannotCreateAnAdminAndInvalidJwtReturns401() throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + signedToken("SERVICE", "service", "auth-service", 60))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profileBody("elevated", "elevated@example.com", "Test", "ADMIN")))
                .andExpect(status().isForbidden());
        for (String token : new String[]{
                signedToken("SERVICE", "access", "auth-service", 60),
                signedToken("SERVICE", "service", "auth-service", -60)}) {
            mockMvc.perform(get("/api/users/by-email").param("email", "test@example.com")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
        assertThat(userRepository.count()).isZero();
    }

    private String signedToken(String role, String type, String subject, int expiresIn) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .issuer("auth-service").subject(subject).claim("role", role).claim("token_type", type)
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(expiresIn))).build());
        jwt.sign(new MACSigner(Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")));
        return jwt.serialize();
    }

    private User saveUser(String username, String email) {
        User user = new User();
        user.setUsername(username);
        user.setFirstName("Vasile");
        user.setLastName("Breban");
        user.setEmail(email);
        user.setRole(Role.CLIENT);

        User saved = userRepository.saveAndFlush(user);

        return userRepository.findById(saved.getId()).orElseThrow();
    }

    private String profileBody(
            String username,
            String email,
            String firstName,
            String role
    ) {
        return """
                {
                  "username": "%s",
                  "firstName": "%s",
                  "lastName": "Breban",
                  "email": "%s",
                  "role": "%s"
                }
                """.formatted(username, firstName, email, role);
    }
}