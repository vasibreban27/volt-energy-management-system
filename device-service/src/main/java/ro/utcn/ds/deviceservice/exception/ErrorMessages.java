package ro.utcn.ds.deviceservice.exception;

public final class ErrorMessages {
    public static final String AUTHENTICATION_REQUIRED = "Authentication is required or the token is invalid";
    public static final String ACCESS_DENIED = "Access is denied";

    public static final String DEVICE_NOT_FOUND = "Device not found";
    public static final String THRESHOLD_ADMIN_ONLY = "Only administrators can change the consumption threshold";
    public static final String USER_NOT_FOUND = "User not found";
    public static final String USER_SERVICE_UNAVAILABLE = "User service is currently unavailable";

    public static final String INVALID_REQUEST = "Invalid request";
    public static final String VALIDATION_FAILED = "Request validation failed";
    public static final String DATA_CONFLICT = "The operation conflicts with the current database state";
    public static final String INTERNAL_ERROR = "An unexpected error occurred";

    private ErrorMessages() {
    }
}