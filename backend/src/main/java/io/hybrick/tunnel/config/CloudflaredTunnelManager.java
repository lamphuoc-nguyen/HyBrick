package io.hybrick.tunnel.config;

import java.io.IOException;
import java.util.List;

/**
 * Manages cloudflared tunnel processes: start and stop individual tunnels.
 */
public interface CloudflaredTunnelManager {

    /**
     * Starts a cloudflared tunnel for the given host URL.
     *
     * @param hostUrl the URL to tunnel (e.g. {@code http://127.0.0.1:3000})
     * @return the started tunnel
     * @throws IOException if the process cannot be started
     * @throws InterruptedException if the thread is interrupted
     */
    CloudflaredTunnel startTunnel(String hostUrl)
            throws IOException, InterruptedException;

    /**
     * Stops a specific tunnel process.
     *
     * @param tunnel the tunnel to stop
     */
    void stopTunnel(CloudflaredTunnel tunnel);

    /**
     * Stops all running cloudflared tunnels.
     */
    void stopAllTunnels();

    /**
     * Returns the list of currently running tunnels.
     */
    List<CloudflaredTunnel> getActiveTunnels();
}

/**
 * Default implementation of {@link CloudflaredTunnelManager}.
 */
class DefaultCloudflaredTunnelManager implements CloudflaredTunnelManager {

    private final String binary;
    private final List<CloudflaredTunnel> activeTunnels = new java.util.ArrayList<>();

    /**
     * Creates the manager.
     *
     * @param binary path to the cloudflared executable
     */
    DefaultCloudflaredTunnelManager(String binary) {
        this.binary = binary;
    }

    @Override
    public CloudflaredTunnel startTunnel(String hostUrl)
            throws IOException, InterruptedException {
        CloudflaredTunnel tunnel = new DefaultCloudflaredTunnel(binary);
        tunnel.start(hostUrl);
        activeTunnels.add(tunnel);
        return tunnel;
    }

    @Override
    public void stopTunnel(CloudflaredTunnel tunnel) {
        tunnel.stop();
        activeTunnels.remove(tunnel);
    }

    @Override
    public void stopAllTunnels() {
        for (CloudflaredTunnel tunnel : new java.util.ArrayList<>(activeTunnels)) {
            tunnel.stop();
        }
        activeTunnels.clear();
    }

    @Override
    public List<CloudflaredTunnel> getActiveTunnels() {
        return new java.util.ArrayList<>(activeTunnels);
    }
}
