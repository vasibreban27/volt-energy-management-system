package ro.utcn.ds.authservice.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.request.CreateUserProfileRequest;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.service.JwtService;
import tools.jackson.databind.ObjectMapper;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class UserServiceClientTest {
    private MockRestServiceServer server;
    private UserServiceClient client;
    private final CreateUserProfileRequest profile = new CreateUserProfileRequest(
            "andrei", "Andrei", "Popescu", "andrei@example.com", Role.CLIENT);

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        JwtService jwt = mock(JwtService.class);
        when(jwt.createServiceToken("user-service")).thenReturn("test-service-token");
        client = new UserServiceClient(builder, jwt, new ObjectMapper(), "http://users.test");
    }

    @ParameterizedTest
    @CsvSource({"email,Email is already in use.", "username,Username is already in use."})
    void preservesConflictAndItsSpecificField(String field, String message) {
        server.expect(requestTo("http://users.test/api/users"))
                .andExpect(header("Authorization", "Bearer test-service-token"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":409,\"message\":\"" + message + "\"}"));
        BusinessException error = catchThrowableOfType(() -> client.createUser(profile), BusinessException.class);
        assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(error.getMessage()).isEqualTo(message);
        assertThat(error.getErrors()).containsExactlyEntriesOf(java.util.Map.of(field, message));
        server.verify();
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"", "not-json", "{\"message\":\"internal detail\"}"})
    void unknownConflictBodyStillReturns409WithoutLeakingDetails(String body) {
        server.expect(requestTo("http://users.test/api/users"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON).body(body));
        BusinessException error = catchThrowableOfType(() -> client.createUser(profile), BusinessException.class);
        assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(error.getMessage()).isEqualTo(ErrorMessages.PROFILE_ALREADY_EXISTS);
        assertThat(error.getErrors()).isEmpty();
        server.verify();
    }

    @Test
    void actualTimeoutReturns504InsteadOfGuessingAConflict() {
        server.expect(requestTo("http://users.test/api/users"))
                .andRespond(withException(new SocketTimeoutException("test read timeout")));
        BusinessException error = catchThrowableOfType(() -> client.createUser(profile), BusinessException.class);
        assertThat(error.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(error.getMessage()).isEqualTo(ErrorMessages.USER_SERVICE_TIMEOUT);
        server.verify();
    }

    @Test
    void actualUpstreamFailureRemains503() {
        server.expect(requestTo("http://users.test/api/users"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("internal detail"));
        BusinessException error = catchThrowableOfType(() -> client.createUser(profile), BusinessException.class);
        assertThat(error.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(error.getMessage()).isEqualTo(ErrorMessages.USER_SERVICE_UNAVAILABLE);
        server.verify();
    }
}
