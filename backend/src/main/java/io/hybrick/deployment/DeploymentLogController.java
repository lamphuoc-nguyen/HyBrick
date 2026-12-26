package io.hybrick.deployment;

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
 * <p>Clients connect to {@code GET /api/v1/deployments/{id}/logs} and receive each log line as a
 * separate SSE event. Existing log history is sent on connect, then new lines stream in as the
 * deployment worker writes them.
 */
@RestController
@RequestMapping("/api/v1/deployments")
public class DeploymentLogController {

    private final DeploymentRepository deployments;
    private final DeploymentLogStore logStore;

    public DeploymentLogController(DeploymentRepository deployments,
                                   DeploymentLogStore logStore) {
        this.deployments = deployments;
        this.logStore = logStore;
    }

    /**
     * Streams deployment logs as Server-Sent Events.
     *
     * <p>The emitter sends the current log backlog immediately, then keeps the connection open so
     * new log lines arrive as they are appended. The connection closes when the client disconnects
     * or after a long idle timeout.
     *
     * @return an SSE emitter streaming log lines for the deployment
     * @throws ResponseStatusException HTTP 404 when no deployment has that id
     */
    @GetMapping(value = "/{id}/logs", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamLogs(@PathVariable String id) {
        UUID uuid = parseUuid(id);
        if (!deployments.existsById(uuid)) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,
                    "Deployment not found: " + id);
        }
        return logStore.subscribe(uuid);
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
