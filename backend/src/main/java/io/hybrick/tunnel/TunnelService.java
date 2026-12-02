package io.hybrick.tunnel;

import io.hybrick.common.ApiException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Opens and closes public tunnels using cloudflared quick tunnels.
 *
 * <p>Two guards keep the demo feature from becoming a resource leak:
 * <ul>
 *   <li>A concurrency limit bounds how many tunnels can be open at once.</li>
 *   <li>A TTL bounds how long any single tunnel lives.</li>
 * </ul>
 */
@Service
public class TunnelService {

    private static final Logger log = LoggerFactory.getLogger(TunnelService.class);

    /**
     * cloudflared prints the generated quick tunnel hostname on stderr, for example
     * {@code https://some-random-name.trycloudflare.com}.
     */
    private static final Pattern PUBLIC_URL_PATTERN =
            Pattern.compile("https://[a-z0-9-]+\\.trycloudflare\\.com");

    private final TunnelProperties properties;
    private final Map<String, Tunnel> tunnels = new ConcurrentHashMap<>();

    public TunnelService(TunnelProperties properties) {
        this.properties = properties;
    }

    /**
     * Opens a tunnel to a local target.
     *
     * @param projectId    project the tunnel belongs to
     * @param deploymentId deployment being exposed
     * @param localUrl     local URL to expose, e.g. {@code http://127.0.0.1:20001}
     * @return the tunnel, including its public URL once cloudflared reports it
     */
    public Tunnel open(String projectId, String deploymentId, String localUrl) {
        if (!properties.enabled()) {
            throw new ApiException(503, "Public tunnels are disabled on this installation");
        }
        if (activeCount() >= properties.maxActive()) {
            throw ApiException.conflict(
                    "The tunnel limit of " + properties.maxActive() + " active tunnel(s) has been reached");
        }

        Tunnel tunnel = new Tunnel(projectId, deploymentId, localUrl, properties.ttlMinutes());
        tunnels.put(tunnel.getId(), tunnel);

        try {
            Process process = new ProcessBuilder(
                    properties.binary(),
                    "tunnel",
                    "--no-autoupdate",
                    "--url", localUrl)
                    .redirectErrorStream(true)
                    .start();
            tunnel.setProcess(process);
            String publicUrl = awaitPublicUrl(process, Duration.ofSeconds(properties.startupTimeoutSeconds()));

            if (publicUrl == null) {
                process.destroyForcibly();
                tunnel.setStatus(TunnelStatus.FAILED);
                throw new ApiException(502,
                        "cloudflared did not report a public URL within "
                                + properties.startupTimeoutSeconds() + " seconds");
            }

            tunnel.setPublicUrl(publicUrl);
            tunnel.setStatus(TunnelStatus.ACTIVE);
            log.info("Opened tunnel {} for project {} -> {}", tunnel.getId(), projectId, publicUrl);
            return tunnel;
        } catch (IOException ex) {
            tunnel.setStatus(TunnelStatus.FAILED);
            tunnels.remove(tunnel.getId());
            throw new ApiException(500,
                    "Unable to start cloudflared. Is it installed and on the PATH? (" + ex.getMessage() + ")");
        }
    }

    /**
     * Closes a tunnel.
     *
     * @param tunnelId tunnel to close
     */
    public void close(String tunnelId) {
        Tunnel tunnel = tunnels.get(tunnelId);
        if (tunnel == null) {
            throw ApiException.notFound("Tunnel", tunnelId);
        }
        terminate(tunnel);
        tunnel.setStatus(TunnelStatus.CLOSED);
        log.info("Closed tunnel {}", tunnelId);
    }

    /** Returns every tunnel HyBrick currently knows about. */
    public Map<String, Tunnel> active() {
        return Map.copyOf(tunnels);
    }

    /** Returns a single tunnel. */
    public Tunnel require(String tunnelId) {
        Tunnel tunnel = tunnels.get(tunnelId);
        if (tunnel == null) {
            throw ApiException.notFound("Tunnel", tunnelId);
        }
        return tunnel;
    }

    /**
     * Closes every tunnel whose TTL has elapsed.
     *
     * @return the number of tunnels that were closed
     */
    public int expireElapsed() {
        int expired = 0;
        for (Tunnel tunnel : tunnels.values()) {
            if (tunnel.getStatus() == TunnelStatus.ACTIVE && tunnel.isExpired()) {
                terminate(tunnel);
                tunnel.setStatus(TunnelStatus.EXPIRED);
                expired++;
                log.info("Tunnel {} reached its TTL and was closed", tunnel.getId());
            }
        }
        return expired;
    }

    /** Number of tunnels that are currently serving traffic. */
    public int activeCount() {
        return (int) tunnels.values().stream()
                .filter(tunnel -> tunnel.getStatus() == TunnelStatus.ACTIVE
                        || tunnel.getStatus() == TunnelStatus.STARTING)
                .count();
    }

    /** Stops the cloudflared process backing a tunnel. */
    private void terminate(Tunnel tunnel) {
        Process process = tunnel.getProcess();
        if (process != null && process.isAlive()) {
            process.destroy();
            try {
                if (!process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
    }

    /**
     * Reads the cloudflared output until the public URL appears.
     *
     * @param process  the running cloudflared process
     * @param timeout  how long to wait
     * @return the public URL, or {@code null} when none was reported in time
     */
    private String awaitPublicUrl(Process process, Duration timeout) {
        Instant deadline = Instant.now().plus(timeout);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            while (Instant.now().isBefore(deadline)) {
                String line = reader.readLine();
                if (line == null) {
                    if (!process.isAlive()) {
                        return null;
                    }
                    continue;
                }
                log.debug("cloudflared: {}", line);
                Matcher matcher = PUBLIC_URL_PATTERN.matcher(line);
                if (matcher.find()) {
                    return matcher.group();
                }
            }
        } catch (IOException ex) {
            log.warn("Unable to read the cloudflared output: {}", ex.getMessage());
        }
        return null;
    }
}
