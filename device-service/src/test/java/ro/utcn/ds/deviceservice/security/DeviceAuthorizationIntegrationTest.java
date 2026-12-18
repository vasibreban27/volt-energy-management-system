package ro.utcn.ds.deviceservice.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.utcn.ds.deviceservice.client.UserServiceClient;
import ro.utcn.ds.deviceservice.domain.Device;
import ro.utcn.ds.deviceservice.repository.DeviceRepository;
import ro.utcn.ds.deviceservice.repository.DeviceOwnerRepository;
import ro.utcn.ds.deviceservice.service.DeviceOwnershipService;
import ro.utcn.ds.deviceservice.service.DeviceService;
import ro.utcn.ds.deviceservice.dto.request.AssignDeviceRequest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import ro.utcn.ds.deviceservice.support.PostgresTestConfiguration;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class DeviceAuthorizationIntegrationTest {

    private static final UUID CLIENT = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID OTHER = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final String BODY = """
            {"name":"Updated meter","description":null,"address":null,"maxConsumption":12.5}
            """;
    /** A client edit that keeps the administrator-defined threshold of the owned device. */
    private static final String CLIENT_BODY = """
            {"name":"Updated meter","description":null,"address":null,"maxConsumption":1.000}
            """;
    @Autowired private MockMvc mvc;
    @Autowired private DeviceRepository repository;
    @Autowired private DeviceOwnerRepository owners;
    @Autowired private DeviceOwnershipService ownership;
    @Autowired private DeviceService service;
    @MockitoBean private UserServiceClient userServiceClient;
    private Device owned;
    private Device foreign;
    private Device unassigned;

    @BeforeEach
    void prepare() {
        repository.deleteAllInBatch();
        owners.deleteAllInBatch();
        owned = device(CLIENT);
        foreign = device(OTHER);
        unassigned = device(null);
    }

    @Test
    void anonymousAndInvalidTokensCannotReadDevices() throws Exception {
        mvc.perform(get("/api/devices")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/devices").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({"access,CLIENT,wrong-issuer,300", "access,CLIENT,auth-service,-120",
            "service,SERVICE,auth-service,300", "refresh,CLIENT,auth-service,300",
            "access,SERVICE,auth-service,300"})
    void rejectsWrongIssuerExpiredAndNonAccessTokens(String type, String role, String issuer, int seconds)
            throws Exception {
        mvc.perform(get("/api/devices").header("Authorization", "Bearer " + token(type, role, issuer, seconds)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void clientListAlwaysUsesTheAuthenticatedOwner() throws Exception {
        mvc.perform(get("/api/devices").header("Authorization", bearer("CLIENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[*].userId", everyItem(is(CLIENT.toString()))));
        mvc.perform(get("/api/devices").param("userId", OTHER.toString())
                        .header("Authorization", bearer("CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCannotReadOrEditForeignOrUnassignedDevices() throws Exception {
        for (Device device : new Device[]{foreign, unassigned}) {
            mvc.perform(get("/api/devices/{id}", device.getId()).header("Authorization", bearer("CLIENT")))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/devices/{id}", device.getId()).header("Authorization", bearer("CLIENT"))
                            .contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isNotFound());
            assertThat(repository.findById(device.getId()).orElseThrow().getName()).isEqualTo("Meter");
        }
    }

    @Test
    void clientCanEditOwnDeviceWithoutChangingAssignment() throws Exception {
        mvc.perform(put("/api/devices/{id}", owned.getId()).header("Authorization", bearer("CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CLIENT_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated meter"))
                .andExpect(jsonPath("$.userId").value(CLIENT.toString()));
        assertThat(repository.findById(owned.getId()).orElseThrow().getName()).isEqualTo("Updated meter");
    }

    @Test
    void clientCannotChangeTheThresholdOfOwnDevice() throws Exception {
        mvc.perform(put("/api/devices/{id}", owned.getId()).header("Authorization", bearer("CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated meter\",\"maxConsumption\":99}"))
                .andExpect(status().isForbidden());
        assertThat(repository.findById(owned.getId()).orElseThrow().getName()).isEqualTo("Meter");
    }

    @Test
    void clientCannotCreateDeleteOrChangeAssignments() throws Exception {
        mvc.perform(post("/api/devices").header("Authorization", bearer("CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/devices/{id}", owned.getId()).header("Authorization", bearer("CLIENT")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/devices/{id}/user", owned.getId()).header("Authorization", bearer("CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + OTHER + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/devices/{id}/user", owned.getId()).header("Authorization", bearer("CLIENT")))
                .andExpect(status().isForbidden());
        assertThat(repository.count()).isEqualTo(3);
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void adminCanListAllDevicesCreateAssignUnassignAndDelete() throws Exception {
        mvc.perform(get("/api/devices").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(post("/api/devices").header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isCreated());
        mvc.perform(put("/api/devices/{id}/user", unassigned.getId()).header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + OTHER + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(OTHER.toString()));
        mvc.perform(delete("/api/devices/{id}/user", unassigned.getId()).header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").isEmpty());
        mvc.perform(delete("/api/devices/{id}", foreign.getId()).header("Authorization", bearer("ADMIN")))
                .andExpect(status().isNoContent());
    }

    @Test
    void cookieWritesNeedCsrfAndExplicitBadHeaderNeverFallsBackToCookie() throws Exception {
        Cookie access = new Cookie("access_token", token("access", "CLIENT", "auth-service", 300));
        mvc.perform(get("/api/devices").cookie(access)).andExpect(status().isOk());
        mvc.perform(get("/api/devices").cookie(access).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/devices").cookie(access).header("Authorization", "Basic invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/devices/{id}", owned.getId()).cookie(access)
                        .contentType(MediaType.APPLICATION_JSON).content(CLIENT_BODY)).andExpect(status().isForbidden());
        mvc.perform(put("/api/devices/{id}", owned.getId()).cookie(access).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(CLIENT_BODY)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"name,SOLAR METER", "address,CLUJ TEST", "description,MAIN KITCHEN"})
    void searchMatchesDetailsAndAlwaysKeepsTheOwnershipFilter(String field, String search) throws Exception {
        for (Device item : new Device[]{owned, foreign}) {
            item.setName("Solar Meter");
            item.setAddress("Cluj Test");
            item.setDescription("Main kitchen");
            repository.saveAndFlush(item);
        }
        mvc.perform(get("/api/devices").param("search", " " + search + " ")
                        .header("Authorization", bearer("CLIENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(owned.getId().toString()));
        mvc.perform(get("/api/devices").param("search", search).param("userId", OTHER.toString())
                        .header("Authorization", bearer("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/devices").param("search", search).param("size", "1").param("page", "1")
                        .header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/devices").param("search", search).param("userId", CLIENT.toString())
                        .header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void oneUserCanOwnSeveralDevicesAndSearchDoesNotChangeAssignments() throws Exception {
        mvc.perform(put("/api/devices/{id}/user", unassigned.getId()).header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + CLIENT + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/devices").param("search", "meter").header("Authorization", bearer("CLIENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        assertThat(repository.findById(owned.getId()).orElseThrow().getUserId()).isEqualTo(CLIENT);
        assertThat(repository.findById(foreign.getId()).orElseThrow().getUserId()).isEqualTo(OTHER);
    }

    @Test
    void searchEscapesWildcardsSupportsNoMatchesAndLimitsInputLength() throws Exception {
        owned.setName("Meter 100%");
        repository.saveAndFlush(owned);
        mvc.perform(get("/api/devices").param("search", "%").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/devices").param("search", "no-match").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/devices").param("search", "x".repeat(101)).header("Authorization", bearer("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void internalCleanupRequiresServiceTokenAndPreservesDevices() throws Exception {
        mvc.perform(delete("/internal/users/{id}/devices", CLIENT).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/internal/users/{id}/devices", CLIENT).header("Authorization", bearer("ADMIN")))
                .andExpect(status().isForbidden());
        String internal = serviceBearer();
        mvc.perform(get("/api/devices").header("Authorization", internal)).andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(delete("/internal/users/{id}/devices", CLIENT).header("Authorization", internal))
                    .andExpect(status().isNoContent());
        }
        assertThat(repository.count()).isEqualTo(3);
        assertThat(repository.findById(owned.getId()).orElseThrow().getUserId()).isNull();
        assertThat(repository.findById(foreign.getId()).orElseThrow().getUserId()).isEqualTo(OTHER);
        mvc.perform(put("/api/devices/{id}/user", unassigned.getId()).header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + CLIENT + "\"}"))
                .andExpect(status().isConflict());
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void cleanupWaitsForInFlightAssignmentAndPreventsLaterAssignments() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        org.mockito.Mockito.doAnswer(invocation -> {
            entered.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Assignment timed out");
            return null;
        }).when(userServiceClient).validateUserExists(CLIENT);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var assignment = executor.submit(() -> service.assignDevice(unassigned.getId(), new AssignDeviceRequest(CLIENT)));
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
            var cleanup = executor.submit(() -> ownership.releaseDeletedUser(CLIENT));
            release.countDown();
            assignment.get(10, TimeUnit.SECONDS);
            cleanup.get(10, TimeUnit.SECONDS);
            assertThat(repository.findAll().stream().noneMatch(device -> CLIENT.equals(device.getUserId()))).isTrue();
            assertThat(owners.findById(CLIENT).orElseThrow().isDeleted()).isTrue();
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private String serviceBearer() throws Exception {
        SignedJWT signed = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .issuer("auth-service").subject("auth-service").claim("role", "SERVICE").claim("token_type", "service")
                .issueTime(Date.from(Instant.now())).expirationTime(Date.from(Instant.now().plusSeconds(60))).build());
        signed.sign(new MACSigner(Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")));
        return "Bearer " + signed.serialize();
    }

    private Device device(UUID owner) {
        Device device = new Device();
        device.setName("Meter");
        device.setMaxConsumption(BigDecimal.ONE);
        device.setUserId(owner);
        return repository.saveAndFlush(device);
    }

    private String bearer(String role) throws Exception {
        return "Bearer " + token("access", role, "auth-service", 300);
    }

    private String token(String type, String role, String issuer, int seconds) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .issuer(issuer).subject(CLIENT.toString()).claim("role", role).claim("token_type", type)
                .issueTime(Date.from(Instant.now().minusSeconds(5)))
                .expirationTime(Date.from(Instant.now().plusSeconds(seconds))).build());
        jwt.sign(new MACSigner(Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")));
        return jwt.serialize();
    }
}
