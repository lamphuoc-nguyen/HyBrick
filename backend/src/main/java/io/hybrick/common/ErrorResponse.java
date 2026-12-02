package io.hybrick.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;

/**
 * RFC 9457 style problem payload returned for every non-2xx response.
 *
 * @param type         URI reference identifying the problem category
 * @param title        Short human readable summary
 * @param status       HTTP status code
 * @param detail       Optional extended explanation
 * @param instance     Optional URI of the specific occurrence
 * @param correlationId Request correlation id, useful for correlating server logs
 * @param errors       Optional field-level validation details
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String type,
        String title,
        int status,
        String detail,
        String instance,
        String correlationId,
        Instant timestamp,
        Map<String, String> errors) {

    public static ErrorResponse of(int status, String title, String detail, String correlationId) {
        return new ErrorResponse(
                "https://hybrick.dev/problems/" + title.toLowerCase().replace(' ', '-'),
                title,
                status,
                detail,
                null,
                correlationId,
                Instant.now(),
                null);
    }

    public static ErrorResponse of(int status, String title, String detail, String correlationId,
                                   Map<String, String> errors) {
        ErrorResponse base = of(status, title, detail, correlationId);
        return new ErrorResponse(base.type(), base.title(), base.status(), base.detail(),
                base.instance(), base.correlationId(), base.timestamp(), errors);
    }
}
