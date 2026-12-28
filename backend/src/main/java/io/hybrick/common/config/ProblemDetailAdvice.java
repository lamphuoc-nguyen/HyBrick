package io.hybrick.common.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Global exception handler producing RFC 9457-style problem details.
 *
 * <p>Every error response includes an HTTP {@code status} and a {@code correlationId} so clients
 * can correlate the response with server-side logs. {@link ResponseStatusException} is mapped to its
 * configured HTTP status; {@link ApiException} is mapped to the status it carries.
 */
@RestControllerAdvice
public class ProblemDetailAdvice {

    /**
     * Handles Spring {@link ResponseStatusException} (e.g. 404 for a missing project).
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> onResponseStatus(ResponseStatusException ex,
                                                                HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        Map<String, Object> body = problem(status, ex.getReason(), request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }

    /**
     * Handles HyBrick {@link ApiException} using the exception's HTTP status.
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> onApiException(ApiException ex,
                                                              HttpServletRequest request) {
        HttpStatus status = ex.getStatus();
        Map<String, Object> body = problem(status, ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }

    private Map<String, Object> problem(HttpStatus status, String title, String path) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", title);
        body.put("status", status.value());
        body.put("detail", title);
        body.put("instance", path);
        body.put("correlationId", UUID.randomUUID().toString());
        return body;
    }
}
