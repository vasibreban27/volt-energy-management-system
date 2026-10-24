package ro.utcn.ds.authservice.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(
        int status,
        String message,
        String path,
        Instant timestamp,

        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        Map<String, String> errors
) { }
