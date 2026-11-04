package ro.utcn.ds.userservice.exception;

public final class ErrorMessages {
    public static final String EMAIL_NOT_FOUND = "User with the supplied email was not found.";
    public static final String USERNAME_NOT_FOUND = "User with the supplied username was not found.";

    public static final String USER_NOT_FOUND = "User with id %s was not found.";

    public static final String USERNAME_ALREADY_EXISTS = "Username is already in use.";

    public static final String EMAIL_ALREADY_EXISTS = "Email is already in use.";

    public static final String INVALID_PAGE_SIZE = "Page size must be between 1 and 100.";

    public static final String INVALID_SORT_FIELD = "Unsupported sort field: %s.";

    public static final String INVALID_REQUEST = "Request validation failed.";

    public static final String INTERNAL_ERROR = "An unexpected error occurred.";

    public static final String INVALID_REQUEST_BODY = "Malformed request body or invalid field value.";

    public static final String INVALID_PARAMETER = "Invalid value for parameter: %s.";

    private ErrorMessages() {}
}
