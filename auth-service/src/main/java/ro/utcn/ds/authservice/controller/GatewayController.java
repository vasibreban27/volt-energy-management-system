package ro.utcn.ds.authservice.controller;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import ro.utcn.ds.authservice.security.GatewayAuthorization;

@Hidden
@RestController
@RequiredArgsConstructor
public class GatewayController {

    private final GatewayAuthorization authorization;

    @GetMapping("/api/auth/authorize")
    public ResponseEntity<Void> authorize(@RequestHeader("X-Forwarded-Method") String method,
                                          @RequestHeader("X-Forwarded-Uri") String uri,
                                          Authentication authentication) {
        authorization.authorize(method, uri, authentication);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
