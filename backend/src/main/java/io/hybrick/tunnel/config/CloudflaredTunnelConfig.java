package io.hybrick.tunnel.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Configuration for cloudflared tunnel process management.
 *
 * <p>Creates the {@link CloudflaredTunnelManager} bean from the configured cloudflared binary
 * path. The bean is only created when tunnelling is enabled.
 */
@Configuration
public class CloudflaredTunnelConfig {

    /**
     * Creates the cloudflared tunnel manager bean.
     *
     * @param binary path to the cloudflared executable
     * @return the tunnel manager
     */
    @Bean
    @Primary
    public CloudflaredTunnelManager cloudflaredTunnelManager(
            @Value("${hybrick.tunnel.binary:cloudflared}") String binary) {
        return new DefaultCloudflaredTunnelManager(binary);
    }
}
