package io.hybrick.tunnel.entity;

import io.hybrick.tunnel.entity.TunnelSession;

/**
 * Public representation of a tunnel session returned by the REST API.
 */
public record TunnelSessionResponse(
        String id,
        String projectId,
        String publicUrl,
        String status,
        String expiresAt
) {

    public TunnelSessionResponse(TunnelSession session) {
        this(
                session.getId() != null ? session.getId().toString() : null,
                session.getProject() != null && session.getProject().getId() != null
                        ? session.getProject().getId().toString()
                        : null,
                session.getPublicUrl(),
                session.getStatus(),
                session.getExpiresAt() != null ? session.getExpiresAt().toString() : null
        );
    }
}
