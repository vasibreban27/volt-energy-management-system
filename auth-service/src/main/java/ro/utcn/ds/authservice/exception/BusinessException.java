package ro.utcn.ds.authservice.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import java.util.Map;

@Getter
public class BusinessException extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> errors;

    public BusinessException(String message, HttpStatus status) {
        this(message, status, Map.of());
    }

    public BusinessException(String message, HttpStatus status, Map<String, String> errors) {
        super(message);
        this.status = status;
        this.errors = Map.copyOf(errors);
    }
}
