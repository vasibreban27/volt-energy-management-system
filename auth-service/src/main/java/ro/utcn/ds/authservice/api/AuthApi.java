package ro.utcn.ds.authservice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import ro.utcn.ds.authservice.dto.request.CreateAccountRequest;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import ro.utcn.ds.authservice.dto.request.LoginRequest;
import ro.utcn.ds.authservice.dto.request.RegisterRequest;
import ro.utcn.ds.authservice.dto.response.AuthResponse;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;

/** HTTP contract for cookie-based authentication; writes require X-XSRF-TOKEN. */
@Tag(name = "Authentication", description = "Local JWT authentication with HttpOnly cookies")
@RequestMapping("/api/auth")
public interface AuthApi {

    /**
     * Initializes CSRF protection before login, registration or session changes.
     * @param token the deferred token supplied by Spring Security
     * @return the token to send in the X-XSRF-TOKEN header
     */
    @Operation(summary = "Initialize the CSRF cookie and return its token")
    @GetMapping("/csrf")
    ResponseEntity<CsrfToken> csrf(@Parameter(hidden = true) CsrfToken token);

    /**
     * Creates a local CLIENT account without logging it in.
     * @param request validated registration fields
     * @return the new profile with status 201
     */
    @Operation(summary = "Register a local account")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created"),
            @ApiResponse(responseCode = "400", description = "Invalid registration fields"),
            @ApiResponse(responseCode = "409", description = "Username or email already exists")
    })
    @PostMapping("/register")
    ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request);

    @Operation(summary = "Create a complete local account", description = "ADMIN only. Creates a profile and BCrypt credentials without changing the caller's session.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created"),
            @ApiResponse(responseCode = "400", description = "Invalid profile or password"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator role or CSRF token required"),
            @ApiResponse(responseCode = "409", description = "Username or email already exists")
    })
    @PostMapping("/admin/users")
    ResponseEntity<UserProfileResponse> createAccount(@Valid @RequestBody CreateAccountRequest request,
                                                     @Parameter(hidden = true) HttpServletRequest servletRequest);

    /**
     * Authenticates local credentials and sets access_token and refresh_token cookies.
     * @param request validated local credentials
     * @return the profile and access-token lifetime in seconds
     */
    @Operation(summary = "Log in and set HttpOnly session cookies")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Session created"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials")
    })
    @PostMapping("/login")
    ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request);

    /**
     * Rotates the refresh token and replaces both session cookies.
     * @param refreshToken the HttpOnly refresh cookie
     * @return the new session metadata, or 401 if the token is invalid
     */
    @Operation(summary = "Rotate the refresh token and renew session cookies")
    @PostMapping("/refresh")
    ResponseEntity<AuthResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = "refresh_token", required = false) String refreshToken);

    /**
     * Revokes the current refresh-token family and clears both session cookies.
     * @param refreshToken the optional HttpOnly refresh cookie
     * @return status 204, including when no session exists
     */
    @Operation(summary = "Log out the current session")
    @PostMapping("/logout")
    ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = "refresh_token", required = false) String refreshToken);

    /**
     * Revokes all refresh tokens for the authenticated profile.
     * @param authentication the verified access-token principal
     * @return status 204 and expired session cookies
     */
    @Operation(summary = "Log out all sessions for the current user")
    @PostMapping("/logout-all")
    ResponseEntity<Void> logoutAll(@Parameter(hidden = true) Authentication authentication);

    /**
     * Returns the current profile without exposing credentials or tokens.
     * @param authentication the verified access-token principal
     * @return the current user profile
     */
    @Operation(summary = "Get the authenticated user")
    @GetMapping("/me")
    ResponseEntity<AuthUserResponse> me(@Parameter(hidden = true) Authentication authentication);
}
