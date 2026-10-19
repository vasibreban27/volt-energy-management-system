package ro.utcn.ds.deviceservice.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import ro.utcn.ds.deviceservice.exception.ErrorMessages;

import java.util.UUID;

@Slf4j
@Component
public class UserServiceClient {

    private final RestClient restClient;

    public UserServiceClient(
            RestClient.Builder builder,
            @Value("${clients.user-service.base-url}") String baseUrl
    ) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    /**
     * Checks whether the specified user exists.
     *
     * @param userId the identifier of the user
     * @throws BusinessException if the user does not exist or the service
     *                           cannot complete the verification
     */
    public void validateUserExists(UUID userId) {
        try {
            ResponseEntity<Void> response = restClient.get()
                    .uri("/api/users/{id}", userId)
                    .retrieve()
                    .toBodilessEntity();

            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new BusinessException(
                        ErrorMessages.USER_SERVICE_UNAVAILABLE,
                        HttpStatus.SERVICE_UNAVAILABLE
                );
            }
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new BusinessException(
                        ErrorMessages.USER_NOT_FOUND,
                        HttpStatus.NOT_FOUND
                );
            }

            log.warn(
                    "User service verification failed with status {}",
                    exception.getStatusCode()
            );

            throw new BusinessException(
                    ErrorMessages.USER_SERVICE_UNAVAILABLE,
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        } catch (RestClientException exception) {
            log.warn("Could not communicate with user service", exception);

            throw new BusinessException(
                    ErrorMessages.USER_SERVICE_UNAVAILABLE,
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }
}