package io.hybrick.tunnel;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * API representation of a tunnel.
 *
 * @param id          tunnel identifier
 * @param projectId   owning project
 * @param deploymentId exposed deployment
 * @param localUrl    local target
 * @param publicUrl   public URL, once established
 * @param status      current tunnel status
 * @param createdAt   creation timestamp
 * @param expiresAt   expiry timestamp
 */
public record TunnelResponse(
        String id,
        String projectId,
        String deploymentId,
        String localUrl,
        String publicUrl,
        String status,
        Instant createdAt,
        Instant expiresAt) {

    public static TunnelResponse from(Tunnel tunnel) {
        return new TunnelResponse(
                tunnel.getId(),
                tunnel.getProjectId(),
                tunnel.getDeploymentId(),
                tunnel.getLocalUrl(),
                tunnel.getPublicUrl(),
                tunnel.getStatus().name(),
                tunnel.getCreatedAt(),
                tunnel.getExpiresAt());
    }
}
