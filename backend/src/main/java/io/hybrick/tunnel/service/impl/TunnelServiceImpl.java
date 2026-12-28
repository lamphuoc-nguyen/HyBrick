package io.hybrick.tunnel.service.impl;

import io.hybrick.deployment.entity.Deployment;
import io.hybrick.deployment.repository.DeploymentRepository;
import io.hybrick.project.entity.Project;
import io.hybrick.project.repository.ProjectRepository;
import io.hybrick.tunnel.config.CloudflaredTunnel;
import io.hybrick.tunnel.config.CloudflaredTunnelManager;
import io.hybrick.tunnel.entity.TunnelSession;
import io.hybrick.tunnel.entity.TunnelSessionResponse;
import io.hybrick.tunnel.repository.TunnelSessionRepository;
import io.hybrick.tunnel.service.TunnelService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link TunnelService}.
 *
 * <p>Manages cloudflared quick tunnel sessions: creates tunnels for running deployments,
 * enforces the concurrency guard ({@code hybrick.tunnel.max-active}), tracks TTL expiry,
 * and stops tunnels on request.
 */
@Service
@Transactional
public class TunnelServiceImpl implements TunnelService {

    private static final String PROVIDER = "CLOUDFLARED";
    private static final String STATUS_CONNECTED = "CONNECTED";
    private static final String STATUS_STOPPED = "STOPPED";
    private static final String STATUS_EXPIRED = "EXPIRED";

    private final ProjectRepository projects;
    private final DeploymentRepository deployments;
    private final TunnelSessionRepository sessions;
    private final ObjectProvider<CloudflaredTunnelManager> tunnelManager;
    private final boolean enabled;
    private final String binary;
    private final int ttlMinutes;
    private final int maxActive;

    /** Active cloudflared processes keyed by session id. */
    private final Map<UUID, CloudflaredTunnel> activeTunnels = new ConcurrentHashMap<>();

    /**
     * Creates the service.
     *
     * @param projects       project repository
     * @param deployments    deployment repository
     * @param sessions       tunnel session repository
     * @param tunnelManager  optional cloudflared tunnel manager
     * @param enabled        whether tunnels are enabled
     * @param binary         cloudflared binary path
     * @param ttlMinutes     tunnel TTL in minutes
     * @param maxActive      maximum concurrent active tunnels
     */
    public TunnelServiceImpl(ProjectRepository projects,
                             DeploymentRepository deployments,
                             TunnelSessionRepository sessions,
                             ObjectProvider<CloudflaredTunnelManager> tunnelManager,
                             @Value("${hybrick.tunnel.enabled:false}") boolean enabled,
                             @Value("${hybrick.tunnel.binary:cloudflared}") String binary,
                             @Value("${hybrick.tunnel.ttl-minutes:60}") int ttlMinutes,
                             @Value("${hybrick.tunnel.max-active:3}") int maxActive) {
        this.projects = Objects.requireNonNull(projects);
        this.deployments = Objects.requireNonNull(deployments);
        this.sessions = Objects.requireNonNull(sessions);
        this.tunnelManager = Objects.requireNonNull(tunnelManager);
        this.enabled = enabled;
        this.binary = binary;
        this.ttlMinutes = ttlMinutes;
        this.maxActive = maxActive;
    }

    @Override
    public Map<String, Object> list() {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("enabled", enabled);
        if (enabled) {
            List<TunnelSessionResponse> sessionResponses = sessions.findAll().stream()
                    .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                    .map(TunnelSessionResponse::new)
                    .collect(Collectors.toList());
            body.put("sessions", sessionResponses);
        }
        return body;
    }

    @Override
    public TunnelSessionResponse createTunnel(UUID projectId) {
        if (!enabled) {
            throw new IllegalStateException("Tunnels are disabled");
        }

        Project project = projects.findById(projectId)
                .orElseThrow(() -> new IllegalStateException(
                        "Project not found: " + projectId));

        // Find the most recent RUNNING deployment
        Deployment runningDeployment = deployments.findFirstByProjectIdAndStatusOrderByCreatedAtDesc(
                projectId, "RUNNING")
                .orElseThrow(() -> new IllegalStateException(
                        "No running deployment for project: " + projectId));

        // Concurrency guard
        long activeCount = sessions.countByStatus(STATUS_CONNECTED);
        if (activeCount >= maxActive) {
            throw new IllegalStateException(
                    "Maximum number of active tunnels (" + maxActive + ") reached");
        }

        int targetPort = runningDeployment.getAssignedPort() != null
                ? runningDeployment.getAssignedPort()
                : project.getContainerPort();

        Instant expiresAt = Instant.now().plus(ttlMinutes, ChronoUnit.MINUTES);

        TunnelSession session = new TunnelSession(project, PROVIDER, targetPort, expiresAt);
        session = sessions.save(session);

        // Start cloudflared process
        CloudflaredTunnelManager manager = tunnelManager.getIfAvailable();
        if (manager == null) {
            session.setStatus(STATUS_STOPPED);
            session.setUpdatedAt(Instant.now());
            sessions.save(session);
            throw new IllegalStateException("cloudflared is not available on this host");
        }

        String hostUrl = "http://127.0.0.1:" + targetPort;
        CloudflaredTunnel tunnel;
        try {
            tunnel = manager.startTunnel(hostUrl);
        } catch (Exception e) {
            session.setStatus(STATUS_STOPPED);
            session.setUpdatedAt(Instant.now());
            sessions.save(session);
            throw new IllegalStateException("Failed to start cloudflared: " + e.getMessage(), e);
        }

        session.setPublicUrl(tunnel.getPublicUrl());
        session.setStatus(STATUS_CONNECTED);
        session.setProcessRef(String.valueOf(tunnel.getProcessId()));
        session.setUpdatedAt(Instant.now());
        session = sessions.save(session);

        // Track the process for later stopping
        activeTunnels.put(session.getId(), tunnel);

        return new TunnelSessionResponse(session);
    }

    @Override
    public void stopTunnel(UUID sessionId) {
        TunnelSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Tunnel session not found: " + sessionId));

        if (!STATUS_CONNECTED.equals(session.getStatus())) {
            throw new IllegalStateException(
                    "Tunnel session is not active: " + sessionId);
        }

        CloudflaredTunnelManager manager = tunnelManager.getIfAvailable();
        if (manager != null) {
            CloudflaredTunnel tunnel = activeTunnels.remove(sessionId);
            if (tunnel != null) {
                manager.stopTunnel(tunnel);
            }
        }

        session.setStatus(STATUS_STOPPED);
        session.setUpdatedAt(Instant.now());
        sessions.save(session);
    }

    @Override
    public List<TunnelSessionResponse> listSessions() {
        return sessions.findAll().stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(TunnelSessionResponse::new)
                .collect(Collectors.toList());
    }

    @Override
    public TunnelSessionResponse getSession(UUID sessionId) {
        return sessions.findById(sessionId)
                .map(TunnelSessionResponse::new)
                .orElseThrow(() -> new IllegalStateException(
                        "Tunnel session not found: " + sessionId));
    }

    @Override
    public void sweepExpired() {
        Instant now = Instant.now();
        List<TunnelSession> expired = sessions.findByStatusInOrderByCreatedAtDesc(
                List.of(STATUS_CONNECTED)).stream()
                .filter(s -> s.getExpiresAt() != null && s.getExpiresAt().isBefore(now))
                .collect(Collectors.toList());

        CloudflaredTunnelManager manager = tunnelManager.getIfAvailable();
        for (TunnelSession session : expired) {
            session.setStatus(STATUS_EXPIRED);
            session.setUpdatedAt(Instant.now());
            sessions.save(session);

            CloudflaredTunnel tunnel = activeTunnels.remove(session.getId());
            if (manager != null && tunnel != null) {
                manager.stopTunnel(tunnel);
            }
        }
    }
}
