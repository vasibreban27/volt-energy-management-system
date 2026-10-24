package ro.utcn.ds.userservice.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ro.utcn.ds.userservice.dto.response.ApiErrorResponse;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException exception,
            HttpServletRequest request
    ) {
        return buildResponse(HttpStatus.FORBIDDEN, "Access is denied.", request, Map.of());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessException(
            BusinessException exception,
            HttpServletRequest request
    ) {
        log.warn(
                "Business error: status={}, message={}",
                exception.getStatus().value(),
                exception.getMessage()
        );

        return buildResponse(
                exception.getStatus(),
                exception.getMessage(),
                request,
                Map.of()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        Map<String, String> errors = new LinkedHashMap<>();

        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(
                        error.getField(),
                        Objects.requireNonNullElse(
                                error.getDefaultMessage(),
                                "Invalid value"
                        )
                )
        );

        log.warn("Request validation failed: path={}", request.getRequestURI());

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                ErrorMessages.INVALID_REQUEST,
                request,
                errors
        );
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiErrorResponse> handleInvalidRequest(
            Exception exception,
            HttpServletRequest request
    ) {
        String message = ErrorMessages.INVALID_REQUEST_BODY;

        if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
            message = ErrorMessages.INVALID_PARAMETER.formatted(mismatch.getName());
        }

        log.warn("Invalid request: path={}, message={}", request.getRequestURI(), message);

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                message,
                request,
                Map.of()
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(
            DataIntegrityViolationException exception,
            HttpServletRequest request
    ) {
        String conflictMessage = resolveConflictMessage(exception);

        if (conflictMessage != null) {
            log.warn("Database uniqueness conflict: {}", conflictMessage);

            return buildResponse(
                    HttpStatus.CONFLICT,
                    conflictMessage,
                    request,
                    Map.of()
            );
        }

        log.error("Unexpected database integrity error", exception);

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorMessages.INTERNAL_ERROR,
                request,
                Map.of()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleException(
            Exception exception,
            HttpServletRequest request
    ) {
        // Preserve HTTP statuses assigned by Spring, such as 404, 405 and 415.
        if (exception instanceof ErrorResponse errorResponse) {
            HttpStatusCode status = errorResponse.getStatusCode();
            String message = ErrorMessages.INTERNAL_ERROR;

            if (status.is4xxClientError()) {
                HttpStatus httpStatus = HttpStatus.resolve(status.value());
                message = httpStatus != null
                        ? httpStatus.getReasonPhrase()
                        : ErrorMessages.INVALID_REQUEST;

                log.warn(
                        "HTTP request error: status={}, path={}",
                        status.value(),
                        request.getRequestURI()
                );
            } else {
                log.error("Unexpected HTTP processing error", exception);
            }

            return ResponseEntity.status(status)
                    .headers(errorResponse.getHeaders())
                    .body(createErrorResponse(status, message, request, Map.of()));
        }

        log.error("Unexpected application error", exception);

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorMessages.INTERNAL_ERROR,
                request,
                Map.of()
        );
    }

    private String resolveConflictMessage(Throwable exception) {
        Throwable current = exception;

        while (current != null) {
            if (current instanceof ConstraintViolationException violation) {
                String constraintName = violation.getConstraintName();

                if ("uk_users_username".equals(constraintName)) {
                    return ErrorMessages.USERNAME_ALREADY_EXISTS;
                }

                if ("uk_users_email".equals(constraintName)) {
                    return ErrorMessages.EMAIL_ALREADY_EXISTS;
                }
            }

            current = current.getCause();
        }

        return null;
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatusCode status,
            String message,
            HttpServletRequest request,
            Map<String, String> errors
    ) {
        return ResponseEntity.status(status)
                .body(createErrorResponse(status, message, request, errors));
    }

    private ApiErrorResponse createErrorResponse(
            HttpStatusCode status,
            String message,
            HttpServletRequest request,
            Map<String, String> errors
    ) {
        return new ApiErrorResponse(
                status.value(),
                message,
                request.getRequestURI(),
                Instant.now(),
                errors
        );
    }
}