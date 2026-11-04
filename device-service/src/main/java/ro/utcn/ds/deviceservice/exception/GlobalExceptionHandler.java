package ro.utcn.ds.deviceservice.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import ro.utcn.ds.deviceservice.dto.response.ApiErrorResponse;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(AccessDeniedException exception, WebRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, "Access is denied.", Map.of(), HttpHeaders.EMPTY, request);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> handleBusinessException(
            BusinessException exception,
            WebRequest request
    ) {
        return buildResponse(
                exception.getStatus(),
                exception.getMessage(),
                Map.of(),
                HttpHeaders.EMPTY,
                request
        );
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> validationErrors = new LinkedHashMap<>();

        exception.getBindingResult().getFieldErrors().forEach(error ->
                validationErrors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage() != null
                                ? error.getDefaultMessage()
                                : "Invalid value"
                )
        );

        return buildResponse(
                status,
                ErrorMessages.VALIDATION_FAILED,
                validationErrors,
                headers,
                request
        );
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<Object> handleInvalidProperty(
            PropertyReferenceException exception,
            WebRequest request
    ) {
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                ErrorMessages.INVALID_REQUEST,
                Map.of(),
                HttpHeaders.EMPTY,
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataIntegrityViolation(
            DataIntegrityViolationException exception,
            WebRequest request
    ) {
        log.warn("Database constraint violation", exception);

        return buildResponse(
                HttpStatus.CONFLICT,
                ErrorMessages.DATA_CONFLICT,
                Map.of(),
                HttpHeaders.EMPTY,
                request
        );
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        HttpStatus resolvedStatus = HttpStatus.resolve(status.value());

        String message;
        if (status.is5xxServerError()) {
            log.error("Request processing failed", exception);
            message = ErrorMessages.INTERNAL_ERROR;
        } else if (status.value() == HttpStatus.BAD_REQUEST.value()) {
            message = ErrorMessages.INVALID_REQUEST;
        } else {
            message = resolvedStatus != null
                    ? resolvedStatus.getReasonPhrase()
                    : ErrorMessages.INVALID_REQUEST;
        }

        return buildResponse(status, message, Map.of(), headers, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpectedException(
            Exception exception,
            WebRequest request
    ) {
        log.error("Unexpected application error", exception);

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorMessages.INTERNAL_ERROR,
                Map.of(),
                HttpHeaders.EMPTY,
                request
        );
    }

    private ResponseEntity<Object> buildResponse(
            HttpStatusCode status,
            String message,
            Map<String, String> validationErrors,
            HttpHeaders headers,
            WebRequest request
    ) {
        HttpStatus resolvedStatus = HttpStatus.resolve(status.value());

        String path = request instanceof ServletWebRequest servletRequest
                ? servletRequest.getRequest().getRequestURI()
                : request.getDescription(false);

        ApiErrorResponse response = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                resolvedStatus != null ? resolvedStatus.getReasonPhrase() : "Error",
                message,
                path,
                validationErrors
        );

        return new ResponseEntity<>(response, headers, status);
    }
}