package io.hybrick.tunnel;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the public tunnel integration.
 *
 * @param enabled       whether tunnels may be opened at all
 * @param binary        path to the cloudflared executable
 * @param ttlMinutes    lifetime of a tunnel before it is closed automatically
 * @param maxActive     maximum number of tunnels that may be open simultaneously
 * @param startupTimeoutSeconds how long to wait for cloudflared to report its public URL
 */
@ConfigurationProperties(prefix = "hybrick.tunnel")
public record TunnelProperties(
        boolean enabled,
        String binary,
        int ttlMinutes,
        int maxActive,
        int startupTimeoutSeconds) {

    public TunnelProperties {
        if (binary == null || binary.isBlank()) {
            binary = "cloudflared";
        }
        if (ttlMinutes <= 0) {
            ttlMinutes = 60;
        }
        if (maxActive <= 0) {
            maxActive = 3;
        }
        if (startupTimeoutSeconds <= 0) {
            startupTimeoutSeconds = 30;
        }
    }
}
