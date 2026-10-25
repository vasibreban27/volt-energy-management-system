package ro.utcn.ds.authservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.RestController;
import ro.utcn.ds.authservice.api.AuthApi;
import ro.utcn.ds.authservice.dto.request.LoginRequest;
import ro.utcn.ds.authservice.dto.request.RegisterRequest;
import ro.utcn.ds.authservice.dto.response.AuthResponse;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;
import ro.utcn.ds.authservice.helper.AuthCookieHelper;
import ro.utcn.ds.authservice.service.AuthService;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AuthController implements AuthApi {

    private final AuthService authService;
    private final AuthCookieHelper authCookieHelper;

    @Override
    public ResponseEntity<CsrfToken> csrf(CsrfToken token) {
        token.getToken();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token);
    }

    @Override
    public ResponseEntity<AuthUserResponse> register(RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Override
    public ResponseEntity<AuthResponse> login(LoginRequest request) {
        return sessionResponse(authService.login(request));
    }

    @Override
    public ResponseEntity<AuthResponse> refresh(String refreshToken) {
        return sessionResponse(authService.refresh(refreshToken));
    }

    @Override
    public ResponseEntity<Void> logout(String refreshToken) {
        authService.logout(refreshToken);
        return clearedSession();
    }

    @Override
    public ResponseEntity<Void> logoutAll(Authentication authentication) {
        authService.logoutAll(UUID.fromString(authentication.getName()));
        return clearedSession();
    }

    @Override
    public ResponseEntity<AuthUserResponse> me(Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.getCurrentUser(UUID.fromString(authentication.getName())));
    }

    private ResponseEntity<AuthResponse> sessionResponse(AuthService.Session session) {
        return ResponseEntity.ok()
                .headers(authCookieHelper.sessionHeaders(session))
                .body(new AuthResponse(session.user(), session.expiresIn()));
    }

    private ResponseEntity<Void> clearedSession() {
        return ResponseEntity.noContent()
                .headers(authCookieHelper.clearedSessionHeaders())
                .build();
    }
}
