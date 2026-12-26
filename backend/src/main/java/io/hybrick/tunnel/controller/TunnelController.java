package io.hybrick.tunnel.controller;

import io.hybrick.tunnel.service.TunnelService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tunnel endpoint reporting whether public tunnelling (cloudflared) is enabled.
 *
 * <p>The controller is thin: it delegates to {@link TunnelService} for the capability check.
 *
 * <p>When tunnelling is disabled the endpoint returns {@code {"enabled": false}} with no session
 * details, so operators can probe the capability without side effects.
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
     * @return a map always containing {@code enabled}; when disabled, no further keys are present
     */
    @GetMapping
    public Map<String, Object> list() {
        return tunnelService.list();
    }
}
