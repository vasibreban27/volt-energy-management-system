package ro.utcn.ds.authservice;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.helper.AuthCookieHelper;
import ro.utcn.ds.authservice.repository.RefreshTokenRepository;
import ro.utcn.ds.authservice.service.JwtService;
import ro.utcn.ds.authservice.support.OAuthTestServer;
import ro.utcn.ds.authservice.support.PostgresTestConfiguration;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "google"})
@Import(PostgresTestConfiguration.class)
class GoogleAuthIntegrationTest {

    private static final OAuthTestServer PROVIDER = new OAuthTestServer();

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private AuthAccountRepository accountRepository;
    @Autowired private RefreshTokenRepository tokenRepository;
    @Autowired private JwtService jwtService;
    @Autowired private AuthCookieHelper cookieHelper;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String registration = "spring.security.oauth2.client.registration.google.";
        registry.add(registration + "client-id", () -> "test-google-client");
        registry.add(registration + "client-secret", () -> "test-google-secret");
        registry.add(registration + "provider", () -> "test-provider");
        registry.add("spring.security.oauth2.client.provider.test-provider.issuer-uri", PROVIDER::baseUrl);
        registry.add("clients.user-service.base-url", PROVIDER::baseUrl);
    }

    @BeforeEach
    void reset() {
        tokenRepository.deleteAllInBatch();
        accountRepository.deleteAllInBatch();
        PROVIDER.reset();
    }

    @AfterAll
    static void closeProvider() {
        PROVIDER.close();
    }

    @Test
    void firstGoogleLoginCreatesClientAndApplicationCookies() throws Exception {
        MvcResult result = googleLogin(Map.of());
        assertSuccessfulLogin(result);
        assertThat(PROVIDER.profileCount()).isEqualTo(1);
        var account = accountRepository.findByGoogleSubject("google-subject-123").orElseThrow();
        assertThat(account.getPasswordHash()).isNull();
        assertThat(account.isEnabled()).isTrue();
        String access = responseCookie(result, "access_token").getValue();
        assertThat(jwtService.validateAccessToken(access).getSubject()).isEqualTo(account.getUserId().toString());
        assertThat(jwtService.validateAccessToken(access).get("role")).isEqualTo("CLIENT");
        String refresh = responseCookie(result, "refresh_token").getValue();
        assertThat(tokenRepository.findAll()).singleElement().satisfies(token -> {
            assertThat(token.getTokenHash()).hasSize(64).isNotEqualTo(refresh);
            assertThat(token.getRevokedAt()).isNull();
        });
        assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).anySatisfy(header -> {
            assertThat(header).startsWith("access_token=").contains("HttpOnly", "SameSite=Lax", "Path=/");
        });
        assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).anySatisfy(header -> {
            assertThat(header).startsWith("refresh_token=").contains("HttpOnly", "SameSite=Lax", "Path=/api/auth");
        });
    }

    @Test
    void repeatedGoogleLoginUsesSubjectAndDoesNotDuplicateOrRelinkProfile() throws Exception {
        MvcResult first = googleLogin(Map.of());
        MvcResult second = googleLogin(Map.of("email", "changed-email@example.com"));
        assertSuccessfulLogin(second);
        assertThat(userId(second)).isEqualTo(userId(first));
        assertThat(accountRepository.count()).isEqualTo(1);
        assertThat(PROVIDER.profileCount()).isEqualTo(1);
        assertThat(tokenRepository.count()).isEqualTo(2);
    }

    @Test
    void googleSessionSupportsMeRefreshAndReplayRevocation() throws Exception {
        MvcResult login = googleLogin(Map.of());
        Cookie access = responseCookie(login, "access_token");
        Cookie oldRefresh = responseCookie(login, "refresh_token");
        mockMvc.perform(get("/api/auth/me").cookie(access)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId(login)));
        MvcResult csrf = csrf(access);
        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(access, oldRefresh, responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)))
                .andExpect(status().isOk()).andReturn();
        Cookie newRefresh = responseCookie(refreshed, "refresh_token");
        assertThat(newRefresh.getValue()).isNotEqualTo(oldRefresh.getValue());
        mockMvc.perform(post("/api/auth/refresh").cookie(oldRefresh, responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(newRefresh, responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)))
                .andExpect(status().isUnauthorized());
        assertThat(tokenRepository.findAll()).allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
    }

    @Test
    void logoutRevokesGoogleSessionAndExpiresCookies() throws Exception {
        MvcResult login = googleLogin(Map.of());
        MvcResult csrf = csrf(responseCookie(login, "access_token"));
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(responseCookie(login, "refresh_token"), responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("access_token", 0))
                .andExpect(cookie().maxAge("refresh_token", 0));
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(responseCookie(login, "refresh_token"), responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAllRevokesEveryGoogleSession() throws Exception {
        MvcResult first = googleLogin(Map.of());
        MvcResult second = googleLogin(Map.of());
        MvcResult csrf = csrf(responseCookie(first, "access_token"));
        mockMvc.perform(post("/api/auth/logout-all")
                        .cookie(responseCookie(first, "access_token"), responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)))
                .andExpect(status().isNoContent());
        for (MvcResult login : new MvcResult[]{first, second}) {
            mockMvc.perform(post("/api/auth/refresh")
                            .cookie(responseCookie(login, "refresh_token"), responseCookie(csrf, "XSRF-TOKEN"))
                            .header("X-XSRF-TOKEN", csrfToken(csrf)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void localLoginStillWorksAndMatchingGoogleEmailIsNotLinked() throws Exception {
        MvcResult csrf = csrf();
        String password = "TestPassword123!";
        mockMvc.perform(post("/api/auth/register").cookie(responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", "local-user", "firstName", "Local",
                                "lastName", "User", "email", "Google-User@example.com", "password", password))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/auth/login").cookie(responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", "local-user", "password", password))))
                .andExpect(status().isOk()).andExpect(cookie().exists("access_token"));
        MvcResult conflict = googleLogin(Map.of());
        assertThat(conflict.getResponse().getStatus()).isEqualTo(409);
        assertThat(accountRepository.findAll()).singleElement().satisfies(account -> {
            assertThat(account.getGoogleSubject()).isNull();
            assertThat(account.getPasswordHash()).isNotBlank();
        });
        assertThat(PROVIDER.profileCount()).isEqualTo(1);
    }

    @Test
    void anotherGoogleSubjectCannotTakeOverTheSameEmail() throws Exception {
        googleLogin(Map.of());
        MvcResult conflict = googleLogin(Map.of("sub", "another-google-subject"));
        assertThat(conflict.getResponse().getStatus()).isEqualTo(409);
        assertThat(accountRepository.count()).isEqualTo(1);
    }

    @Test
    void googleOnlyAccountCannotLogInWithAPassword() throws Exception {
        MvcResult login = googleLogin(Map.of());
        String username = mapper.readTree(login.getResponse().getContentAsString()).path("user").path("username").asString();
        MvcResult csrf = csrf();
        mockMvc.perform(post("/api/auth/login").cookie(responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", username, "password", "AnyPassword123!"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unverifiedEmailAndIncompleteNewProfileAreRejected() throws Exception {
        assertThat(googleLogin(Map.of("email_verified", false)).getResponse().getStatus()).isEqualTo(401);
        assertThat(googleLogin(Map.of("family_name", "")).getResponse().getStatus()).isEqualTo(400);
        assertThat(accountRepository.count()).isZero();
        assertThat(PROVIDER.profileCount()).isZero();
    }

    @Test
    void disabledGoogleAccountCannotLogIn() throws Exception {
        googleLogin(Map.of());
        var account = accountRepository.findAll().getFirst();
        account.setEnabled(false);
        accountRepository.saveAndFlush(account);
        assertThat(googleLogin(Map.of()).getResponse().getStatus()).isEqualTo(401);
        assertThat(tokenRepository.count()).isEqualTo(1);
    }

    @Test
    void userServiceFailureReturns503WithoutCreatingAnAccount() throws Exception {
        PROVIDER.usersUnavailable();
        assertThat(googleLogin(Map.of()).getResponse().getStatus()).isEqualTo(503);
        assertThat(accountRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"nonce", "iss", "aud", "exp", "bad_signature"})
    void oidcRejectsInvalidTokensBeforeProvisioning(String claim) throws Exception {
        Object value = switch (claim) {
            case "iss" -> "https://another-issuer.example";
            case "exp" -> Instant.now().minusSeconds(600).getEpochSecond();
            case "bad_signature" -> true;
            default -> "invalid-claim";
        };
        assertThat(googleLogin(Map.of(claim, value)).getResponse().getStatus()).isEqualTo(401);
        assertThat(PROVIDER.profileCount()).isZero();
        assertThat(accountRepository.count()).isZero();
    }

    @Test
    void wrongStateAndMissingAuthorizationRequestAreRejected() throws Exception {
        MvcResult start = beginGoogle();
        MockHttpSession session = (MockHttpSession) start.getRequest().getSession(false);
        mockMvc.perform(get("/login/oauth2/code/google").session(session).param("state", "wrong-state")
                        .param("code", "not-exchanged"))
                .andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
        mockMvc.perform(get("/login/oauth2/code/google").param("state", "orphaned-state")
                        .param("code", "not-exchanged"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cancellingConsentClearsTemporarySessionAndDoesNotLeakProviderError() throws Exception {
        MvcResult start = beginGoogle();
        MockHttpSession session = (MockHttpSession) start.getRequest().getSession(false);
        String state = UriComponentsBuilder.fromUriString(start.getResponse().getRedirectedUrl())
                .build().getQueryParams().getFirst("state");
        mockMvc.perform(get("/login/oauth2/code/google").session(session)
                        .param("state", UriUtils.decode(state, StandardCharsets.UTF_8)).param("error", "access_denied")
                        .param("error_description", "provider-detail-must-not-leak"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("provider-detail-must-not-leak"))));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void temporaryOAuthSessionDoesNotAuthenticateTheApiAndCsrfRemainsRequired() throws Exception {
        MvcResult start = beginGoogle();
        mockMvc.perform(get("/api/auth/me").session((MockHttpSession) start.getRequest().getSession(false)))
                .andExpect(status().isUnauthorized());
        MvcResult login = googleLogin(Map.of());
        mockMvc.perform(post("/api/auth/refresh").cookie(responseCookie(login, "refresh_token")))
                .andExpect(status().isForbidden());
    }

    @Test
    void clearingOAuthStateReplacesQueuedSessionCookieAndPreservesOtherCookies() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession();
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.addHeader(HttpHeaders.SET_COOKIE, "AUTH_OAUTH_STATE=renewed-session; Path=/; HttpOnly");
        response.addHeader(HttpHeaders.SET_COOKIE, "unrelated=value; Path=/");
        cookieHelper.clearOAuthSession(request, response);
        assertThat(response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith("AUTH_OAUTH_STATE=")))
                .singleElement().satisfies(header -> assertThat(header).contains("Max-Age=0"));
        assertThat(response.getHeaders(HttpHeaders.SET_COOKIE)).contains("unrelated=value; Path=/");
    }

    @Test
    void browserGoogleLoginSetsCookiesAndRedirectsToFrontendWithoutTokensInUrl() throws Exception {
        MvcResult result = googleLogin(Map.of(), true);
        assertThat(result.getResponse().getStatus()).isEqualTo(303);
        assertThat(result.getResponse().getHeader("Location"))
                .isEqualTo("http://localhost:5173/auth/google/callback");
        assertThat(result.getResponse().getContentAsString()).isEmpty();
        mockMvc.perform(get("/api/auth/me").cookie(responseCookie(result, "access_token")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("CLIENT"));
        assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).anySatisfy(header ->
                assertThat(header).startsWith("refresh_token=").contains("HttpOnly"));
    }

    @Test
    void browserGoogleConflictRedirectsWithSafeErrorAndNeverLinksExistingEmail() throws Exception {
        googleLogin(Map.of());
        MvcResult result = googleLogin(Map.of("sub", "another-google-subject"), true);
        assertThat(result.getResponse().getStatus()).isEqualTo(303);
        assertThat(result.getResponse().getHeader("Location"))
                .isEqualTo("http://localhost:5173/auth/google/callback?error=email_conflict");
        assertThat(result.getResponse().getCookie("access_token")).isNull();
        assertThat(accountRepository.count()).isEqualTo(1);
    }

    @Test
    void cancelledBrowserConsentRedirectsWithoutLeakingProviderDetails() throws Exception {
        MvcResult start = beginGoogle(true);
        var session = (MockHttpSession) start.getRequest().getSession(false);
        String state = UriComponentsBuilder.fromUriString(start.getResponse().getRedirectedUrl())
                .build().getQueryParams().getFirst("state");
        mockMvc.perform(get("/login/oauth2/code/google").session(session)
                        .param("state", UriUtils.decode(state, StandardCharsets.UTF_8))
                        .param("error", "access_denied").param("error_description", "private-provider-detail"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "http://localhost:5173/auth/google/callback?error=authentication_failed"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void browserGoogleUserServiceOutageRedirectsWithServiceError() throws Exception {
        PROVIDER.usersUnavailable();
        MvcResult result = googleLogin(Map.of(), true);
        assertThat(result.getResponse().getStatus()).isEqualTo(303);
        assertThat(result.getResponse().getHeader("Location"))
                .isEqualTo("http://localhost:5173/auth/google/callback?error=service_unavailable");
        assertThat(accountRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"email", "username"})
    void localRegistrationPropagatesTheSpecificUserServiceConflict(String duplicateField) throws Exception {
        MvcResult csrf = csrf();
        var initial = Map.of("username", "original", "firstName", "Local", "lastName", "User",
                "email", "original@example.com", "password", "TestPassword123!");
        mockMvc.perform(post("/api/auth/register").cookie(responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(initial)))
                .andExpect(status().isCreated());
        var duplicate = new java.util.HashMap<>(initial);
        duplicate.put(duplicateField.equals("email") ? "username" : "email",
                duplicateField.equals("email") ? "different" : "different@example.com");
        String expectedMessage = duplicateField.equals("email") ? "Email is already in use." : "Username is already in use.";
        mockMvc.perform(post("/api/auth/register").cookie(responseCookie(csrf, "XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken(csrf)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(expectedMessage))
                .andExpect(jsonPath("$.errors." + duplicateField).value(expectedMessage));
        assertThat(accountRepository.count()).isEqualTo(1);
        assertThat(PROVIDER.profileCount()).isEqualTo(1);
    }

    private MvcResult beginGoogle() throws Exception {
        return beginGoogle(false);
    }

    private MvcResult beginGoogle(boolean webFlow) throws Exception {
        var request = get("/oauth2/authorization/google");
        if (webFlow) request.param("flow", "web");
        return mockMvc.perform(request)
                .andExpect(status().is3xxRedirection()).andReturn();
    }

    private MvcResult googleLogin(Map<String, Object> claims) throws Exception {
        return googleLogin(claims, false);
    }

    private MvcResult googleLogin(Map<String, Object> claims, boolean webFlow) throws Exception {
        MvcResult start = beginGoogle(webFlow);
        var params = UriComponentsBuilder.fromUriString(start.getResponse().getRedirectedUrl())
                .build().getQueryParams();
        String code = UUID.randomUUID().toString();
        PROVIDER.addCode(code, UriUtils.decode(params.getFirst("nonce"), StandardCharsets.UTF_8), claims);
        MockHttpSession session = (MockHttpSession) start.getRequest().getSession(false);
        MvcResult result = mockMvc.perform(get("/login/oauth2/code/google").session(session)
                        .param("state", UriUtils.decode(params.getFirst("state"), StandardCharsets.UTF_8))
                        .param("code", code)).andReturn();
        assertThat(session.isInvalid()).isTrue();
        return result;
    }

    private void assertSuccessfulLogin(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var json = mapper.readTree(result.getResponse().getContentAsString());
        assertThat(json.path("user").path("role").asString()).isEqualTo("CLIENT");
        assertThat(json.path("expiresIn").asLong()).isEqualTo(1800);
        assertThat(json.has("accessToken")).isFalse();
        assertThat(json.has("refreshToken")).isFalse();
    }

    private String userId(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString()).path("user").path("id").asString();
    }

    private MvcResult csrf(Cookie... cookies) throws Exception {
        var request = get("/api/auth/csrf");
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn();
    }

    private String csrfToken(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }

    private Cookie responseCookie(MvcResult result, String name) {
        Cookie cookie = result.getResponse().getCookie(name);
        assertThat(cookie).as("Cookie %s", name).isNotNull();
        return cookie;
    }
}
