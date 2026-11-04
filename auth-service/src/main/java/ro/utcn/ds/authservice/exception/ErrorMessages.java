package ro.utcn.ds.authservice.exception;

public final class ErrorMessages {
    public static final String GOOGLE_AUTHENTICATION_FAILED = "Google authentication failed or was cancelled. Please start again.";
    public static final String GOOGLE_EMAIL_NOT_VERIFIED = "A verified Google email address is required.";
    public static final String GOOGLE_EMAIL_CONFLICT = "An account already uses this email. Sign in with the original login method; automatic linking is disabled.";
    public static final String GOOGLE_PROFILE_INCOMPLETE = "Google must provide a valid email, first name and last name to create a profile.";
    public static final String INVALID_CREDENTIALS = "Invalid username or password.";
    public static final String INVALID_REFRESH_TOKEN = "Refresh token is missing, expired or revoked.";
    public static final String UNAUTHORIZED = "Authentication is required or the access token is invalid.";
    public static final String FORBIDDEN = "Access is denied or the CSRF token is invalid.";
    public static final String USER_NOT_FOUND = "User profile was not found.";
    public static final String PROFILE_ALREADY_EXISTS = "Username or email is already in use.";
    public static final String EMAIL_ALREADY_EXISTS = "Email is already in use.";
    public static final String USERNAME_ALREADY_EXISTS = "Username is already in use.";
    public static final String USER_SERVICE_UNAVAILABLE = "User service is unavailable.";
    public static final String USER_SERVICE_TIMEOUT = "User service did not respond in time.";
    public static final String PASSWORD_TOO_LONG = "Password must not exceed 72 UTF-8 bytes.";
    public static final String INVALID_REQUEST = "Request validation failed.";
    public static final String INTERNAL_ERROR = "An unexpected error occurred.";
    public static final String INVALID_REQUEST_BODY = "Malformed request body or invalid field value.";
    public static final String INVALID_PARAMETER = "Invalid value for parameter: %s.";

    private ErrorMessages() {
    }
}
