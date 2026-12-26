package io.hybrick.deployment.controller;

import io.hybrick.deployment.service.DeploymentLogService;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST controller for streaming deployment logs over Server-Sent Events.
 *
 * <p>The controller is thin: it parses path variables and delegates to
 * {@link DeploymentLogService}. Clients connect to
 * {@code GET /api/v1/deployments/{id}/logs} and receive each log line as a separate SSE event.
 */
@RestController
@RequestMapping("/api/v1/deployments")
public class DeploymentLogController {

    private final DeploymentLogService logService;

    public DeploymentLogController(DeploymentLogService logService) {
        this.logService = logService;
    }

    /**
     * Streams deployment logs as Server-Sent Events.
     *
     * <p>The emitter sends the current log backlog immediately, then keeps the connection open so
     * new log lines arrive as they are appended.
     *
     * @return an SSE emitter streaming log lines for the deployment
     */
    @GetMapping(value = "/{id}/logs", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamLogs(@PathVariable String id) {
        return logService.subscribe(parseUuid(id));
    }

    private UUID parseUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,
                    "Deployment not found: " + id);
        }
    }
}
