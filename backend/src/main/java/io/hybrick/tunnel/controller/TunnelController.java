package io.hybrick.tunnel.controller;

import io.hybrick.tunnel.entity.TunnelSessionResponse;
import io.hybrick.tunnel.service.TunnelService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tunnel endpoint for public tunnelling (cloudflared) management.
 *
 * <p>Endpoints:
 * <ul>
 *   <li>{@code GET /api/v1/tunnels} — tunnel capability and active sessions</li>
 *   <li>{@code POST /api/v1/projects/{id}/tunnel} — create a quick tunnel</li>
 *   <li>{@code DELETE /api/v1/tunnels/{sessionId}} — stop a tunnel session</li>
 * </ul>
 *
 * <p>When tunnelling is disabled, the endpoints report {@code {"enabled": false}} and reject
 * mutating requests.
 */
@RestController
@RequestMapping("/api/v1/tunnels")
public class TunnelController {

    private final TunnelService tunnelService;

    public TunnelController(TunnelService tunnelService) {
        this.tunnelService = tunnelService;
    }

    /**
     * Returns the tunnel capability and current sessions.
     *
     * @return a map always containing {@code enabled}; when enabled, includes {@code sessions}
     */
    @GetMapping
    public Map<String, Object> list() {
        return tunnelService.list();
    }

    /**
     * Creates a quick tunnel for the given project.
     *
     * <p>The project must have a {@code RUNNING} deployment. The concurrency guard is enforced
     * before creating the tunnel.
     *
     * @param id the project id
     * @return the created tunnel session with HTTP 201
     */
    @PostMapping("/projects/{id}/tunnel")
    @ResponseStatus(HttpStatus.CREATED)
    public TunnelSessionResponse createTunnel(@PathVariable UUID id) {
        return tunnelService.createTunnel(id);
    }

    /**
     * Stops the tunnel session with the given id.
     *
     * @param sessionId the tunnel session to stop
     * @return HTTP 204 on success
     */
    @DeleteMapping("/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void stopTunnel(@PathVariable UUID sessionId) {
        tunnelService.stopTunnel(sessionId);
    }
}
