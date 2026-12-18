package ro.utcn.ds.authservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ro.utcn.ds.authservice.service.JwtService;

import java.util.UUID;

@Component
public class DeviceServiceClient {
    private final RestClient restClient;

    public DeviceServiceClient(RestClient.Builder builder, JwtService jwtService,
                               @Value("${clients.device-service.base-url}") String baseUrl) {
        restClient = builder.baseUrl(baseUrl).requestInterceptor((request, body, execution) -> {
            request.getHeaders().setBearerAuth(jwtService.createServiceToken("device-service"));
            return execution.execute(request, body);
        }).build();
    }

    public void releaseDevices(UUID userId) {
        restClient.delete().uri("/internal/users/{id}/devices", userId).retrieve().toBodilessEntity();
    }
}
