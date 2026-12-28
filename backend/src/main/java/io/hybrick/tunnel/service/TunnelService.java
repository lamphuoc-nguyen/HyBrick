package io.hybrick.tunnel.service;

import io.hybrick.tunnel.entity.TunnelSessionResponse;
import java.util.List;
import java.util.UUID;

/**
 * Business logic for tunnel sessions: create, stop, list, and expire.
 *
 * <p>Service layer owns the tunnel lifecycle: concurrency guard, TTL expiry, and cloudflared
 * process management. Controllers remain thin.
 */
public interface TunnelService {

    /**
     * Returns the tunnel capability and current sessions.
     *
     * @return a map always containing {@code enabled}; when enabled, includes {@code sessions}
     */
    java.util.Map<String, Object> list();

    /**
     * Creates a tunnel for the given project.
     *
     * <p>The project must have a {@code RUNNING} deployment. The concurrency guard
     * ({@code hybrick.tunnel.max-active}) is enforced before creating the tunnel.
     *
     * @param projectId the project to expose
     * @return the created tunnel session
     * @throws IllegalStateException if tunnels are disabled, the project has no running
     *                               deployment, or the concurrency limit is reached
     */
    TunnelSessionResponse createTunnel(UUID projectId);

    /**
     * Stops the tunnel session with the given id.
     *
     * @param sessionId the tunnel session to stop
     * @throws IllegalStateException if no session exists with that id
     */
    void stopTunnel(UUID sessionId);

    /**
     * Returns all tunnel sessions, most recent first.
     */
    List<TunnelSessionResponse> listSessions();

    /**
     * Returns the tunnel session with the given id.
     *
     * @throws IllegalStateException if no session exists with that id
     */
    TunnelSessionResponse getSession(UUID sessionId);

    /**
     * Marks all {@code CONNECTED} sessions whose {@code expiresAt} has passed as
     * {@code EXPIRED} and stops their cloudflared processes.
     */
    void sweepExpired();
}
