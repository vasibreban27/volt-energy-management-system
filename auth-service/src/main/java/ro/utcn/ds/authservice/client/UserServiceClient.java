package ro.utcn.ds.authservice.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ro.utcn.ds.authservice.dto.request.CreateUserProfileRequest;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.service.JwtService;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Component
public class UserServiceClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public UserServiceClient(
            RestClient.Builder builder,
            JwtService jwtService,
            ObjectMapper objectMapper,
            @Value("${clients.user-service.base-url}") String baseUrl
    ) {
        this.objectMapper = objectMapper;
        this.restClient = builder.baseUrl(baseUrl)
                .requestInterceptor((request, body, execution) -> {
                    if (!request.getHeaders().containsHeader("Authorization")) {
                        request.getHeaders().setBearerAuth(jwtService.createServiceToken("user-service"));
                    }
                    return execution.execute(request, body);
                }).build();
    }

    /** Creates a profile without sending credentials to user-service. */
    public UserProfileResponse createUser(CreateUserProfileRequest request) {
        return execute(() -> restClient.post().uri("/api/users")
                .body(request).retrieve().body(UserProfileResponse.class));
    }

    public UserProfileResponse createUser(CreateUserProfileRequest request, String administratorToken) {
        return execute(() -> restClient.post().uri("/api/users")
                .headers(headers -> headers.setBearerAuth(administratorToken))
                .body(request).retrieve().body(UserProfileResponse.class));
    }

    /** Returns a profile, or null when the supplied username does not exist. */
    public UserProfileResponse findByUsername(String username) {
        try {
            return execute(() -> restClient.get()
                    .uri(builder -> builder.path("/api/users/by-username")
                            .queryParam("username", username).build())
                    .retrieve().body(UserProfileResponse.class));
        } catch (BusinessException exception) {
            if (exception.getStatus() == HttpStatus.NOT_FOUND) {
                return null;
            }
            throw exception;
        }
    }

    /** Returns the current profile of an existing user. */
    public UserProfileResponse getUser(UUID userId) {
        return execute(() -> restClient.get().uri("/api/users/{id}", userId)
                .retrieve().body(UserProfileResponse.class));
    }

    /** Returns a matching email profile, or null; never associates it with Google. */
    public UserProfileResponse findByEmail(String email) {
        try {
            return execute(() -> restClient.get()
                    .uri(builder -> builder.path("/api/users/by-email")
                            .queryParam("email", email).build())
                    .retrieve().body(UserProfileResponse.class));
        } catch (BusinessException exception) {
            if (exception.getStatus() == HttpStatus.NOT_FOUND) {
                return null;
            }
            throw exception;
        }
    }

    /** Also safe to repeat after a lost response during account cleanup. */
    public void deleteUser(UUID userId) {
        try {
            execute(() -> restClient.delete().uri("/api/users/{id}", userId)
                    .retrieve().toBodilessEntity());
        } catch (BusinessException exception) {
            if (exception.getStatus() != HttpStatus.NOT_FOUND) throw exception;
        }
    }

    private <T> T execute(Supplier<T> operation) {
        try {
            T result = operation.get();
            if (result == null) {
                throw new BusinessException(ErrorMessages.USER_SERVICE_UNAVAILABLE,
                        HttpStatus.SERVICE_UNAVAILABLE);
            }
            return result;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 401) {
                throw new BusinessException(ErrorMessages.UNAUTHORIZED, HttpStatus.UNAUTHORIZED);
            }
            if (exception.getStatusCode().value() == 403) {
                throw new BusinessException(ErrorMessages.FORBIDDEN, HttpStatus.FORBIDDEN);
            }
            if (exception.getStatusCode().value() == 404) {
                throw new BusinessException(ErrorMessages.USER_NOT_FOUND, HttpStatus.NOT_FOUND);
            }
            if (exception.getStatusCode().value() == 409) {
                throw conflict(exception);
            }
            log.warn("User service request failed: status={}", exception.getStatusCode().value());
            throw new BusinessException(ErrorMessages.USER_SERVICE_UNAVAILABLE,
                    HttpStatus.SERVICE_UNAVAILABLE);
        } catch (RestClientException exception) {
            Throwable cause = exception.getMostSpecificCause();
            // Exception messages can contain request data; log only the cause type.
            log.warn("User service communication failed: exception={}, cause={}",
                    exception.getClass().getSimpleName(), cause.getClass().getSimpleName());
            if (exception.contains(SocketTimeoutException.class) || exception.contains(HttpTimeoutException.class)) {
                throw new BusinessException(ErrorMessages.USER_SERVICE_TIMEOUT, HttpStatus.GATEWAY_TIMEOUT);
            }
            throw new BusinessException(ErrorMessages.USER_SERVICE_UNAVAILABLE,
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private BusinessException conflict(RestClientResponseException exception) {
        try {
            String message = objectMapper.readTree(exception.getResponseBodyAsString())
                    .path("message").asString();
            // Preserve only recognized public errors, never arbitrary upstream details.
            if (ErrorMessages.EMAIL_ALREADY_EXISTS.equals(message)) {
                return new BusinessException(message, HttpStatus.CONFLICT, Map.of("email", message));
            }
            if (ErrorMessages.USERNAME_ALREADY_EXISTS.equals(message)) {
                return new BusinessException(message, HttpStatus.CONFLICT, Map.of("username", message));
            }
        } catch (RuntimeException ignored) {
            // An empty or malformed conflict body must still remain a 409.
        }
        return new BusinessException(ErrorMessages.PROFILE_ALREADY_EXISTS, HttpStatus.CONFLICT);
    }
}
