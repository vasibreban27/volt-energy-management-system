package ro.utcn.ds.authservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import ro.utcn.ds.authservice.security.JwtKeys;

import java.time.Duration;
import java.util.Map;

/** Publishes the public key that verifies application JWTs. Services call it on the internal network. */
@RestController
@RequiredArgsConstructor
public class JwksController {
    private final JwtKeys keys;

    @GetMapping("/.well-known/jwks.json")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(keys.jwks());
    }
}
