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

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Component
public class UserServiceClient {

    private final RestClient restClient;

    public UserServiceClient(
            RestClient.Builder builder,
            JwtService jwtService,
            @Value("${clients.user-service.base-url}") String baseUrl
    ) {
        this.restClient = builder.baseUrl(baseUrl)
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().setBearerAuth(jwtService.createServiceToken());
                    return execution.execute(request, body);
                }).build();
    }

    /** Creates a profile without sending credentials to user-service. */
    public UserProfileResponse createUser(CreateUserProfileRequest request) {
        return execute(() -> restClient.post().uri("/api/users")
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

    /** Removes a newly created profile if local credential persistence fails. */
    public void deleteUser(UUID userId) {
        execute(() -> restClient.delete().uri("/api/users/{id}", userId)
                .retrieve().toBodilessEntity());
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
            if (exception.getStatusCode().value() == 404) {
                throw new BusinessException(ErrorMessages.USER_NOT_FOUND, HttpStatus.NOT_FOUND);
            }
            if (exception.getStatusCode().value() == 409) {
                throw new BusinessException(ErrorMessages.PROFILE_ALREADY_EXISTS, HttpStatus.CONFLICT);
            }
            log.warn("User service request failed: status={}", exception.getStatusCode().value());
            throw new BusinessException(ErrorMessages.USER_SERVICE_UNAVAILABLE,
                    HttpStatus.SERVICE_UNAVAILABLE);
        } catch (RestClientException exception) {
            log.warn("User service communication failed: exception={}",
                    exception.getClass().getSimpleName());
            throw new BusinessException(ErrorMessages.USER_SERVICE_UNAVAILABLE,
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
