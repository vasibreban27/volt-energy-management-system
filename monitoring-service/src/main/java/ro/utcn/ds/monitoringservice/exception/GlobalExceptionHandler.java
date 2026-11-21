package ro.utcn.ds.monitoringservice.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import ro.utcn.ds.monitoringservice.dto.response.ApiErrorResponse;

import java.time.Instant;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(AccessDeniedException exception, WebRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, "Access is denied.", HttpHeaders.EMPTY, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("Request processing failed", exception);
        }
        String message = status.is5xxServerError() ? "An unexpected error occurred."
                : status.value() == HttpStatus.BAD_REQUEST.value() ? "Invalid request."
                : HttpStatus.valueOf(status.value()).getReasonPhrase();
        return buildResponse(status, message, headers, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception exception, WebRequest request) {
        log.error("Unexpected application error", exception);
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.", HttpHeaders.EMPTY, request);
    }

    private ResponseEntity<Object> buildResponse(HttpStatusCode status, String message,
            HttpHeaders headers, WebRequest request) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        String path = request instanceof ServletWebRequest servletRequest
                ? servletRequest.getRequest().getRequestURI() : request.getDescription(false);
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(), status.value(), resolved == null ? "Error" : resolved.getReasonPhrase(),
                message, path, Map.of());
        return new ResponseEntity<>(body, headers, status);
    }
}
