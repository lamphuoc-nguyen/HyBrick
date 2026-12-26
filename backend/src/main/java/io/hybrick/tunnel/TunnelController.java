package io.hybrick.tunnel;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tunnel endpoint reporting whether public tunnelling (cloudflared) is enabled.
 *
 * <p>When tunnelling is disabled the endpoint returns {@code {"enabled": false}} with no session
 * details, so operators can probe the capability without side effects.
 */
@RestController
@RequestMapping("/api/v1/tunnels")
public class TunnelController {

    @Value("${hybrick.tunnel.enabled:false}")
    private boolean enabled;

    /**
     * Returns the tunnel capability and current sessions.
     *
     * @return a map always containing {@code enabled}; when disabled, no further keys are present
     */
    @GetMapping
    public Map<String, Object> list() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enabled", enabled);
        return body;
    }
}
