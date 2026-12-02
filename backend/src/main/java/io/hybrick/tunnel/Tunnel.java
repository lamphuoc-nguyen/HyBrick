package io.hybrick.tunnel;

import java.time.Instant;
import java.util.UUID;

/**
 * A public tunnel exposing a local deployment to the internet.
 *
 * <p>Tunnels are ephemeral by design. Every tunnel carries an expiry timestamp and is closed by
 * the expiry sweeper once that moment passes.
 */
public class Tunnel {

    private final String id;
    private final String projectId;
    private final String deploymentId;
    private final String localUrl;
    private final Instant createdAt;
    private final Instant expiresAt;

    private volatile String publicUrl;
    private volatile TunnelStatus status = TunnelStatus.STARTING;
    private volatile Process process;

    public Tunnel(String projectId, String deploymentId, String localUrl, int ttlMinutes) {
        this.id = UUID.randomUUID().toString();
        this.projectId = projectId;
        this.deploymentId = deploymentId;
        this.localUrl = localUrl;
        this.createdAt = Instant.now();
        this.expiresAt = createdAt.plusSeconds(ttlMinutes * 60L);
    }

    public String getId() {
        return id;
    }

    public String getProjectId() {
        return projectId;
    }

    public String getDeploymentId() {
        return deploymentId;
    }

    public String getLocalUrl() {
        return localUrl;
    }

    public String getPublicUrl() {
        return publicUrl;
    }

    public void setPublicUrl(String publicUrl) {
        this.publicUrl = publicUrl;
    }

    public TunnelStatus getStatus() {
        return status;
    }

    public void setStatus(TunnelStatus status) {
        this.status = status;
    }

    public Process getProcess() {
        return process;
    }

    public void setProcess(Process process) {
        this.process = process;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }
}
