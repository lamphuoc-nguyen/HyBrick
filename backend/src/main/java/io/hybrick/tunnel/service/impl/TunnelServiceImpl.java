package io.hybrick.tunnel.service.impl;

import io.hybrick.tunnel.service.TunnelService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link TunnelService}.
 *
 * <p>Reads the tunnel enabled flag from configuration and reports it. When tunnelling is disabled,
 * only {@code {"enabled": false}} is returned with no session details.
 */
@Service
public class TunnelServiceImpl implements TunnelService {

    private final boolean enabled;

    /**
     * Creates the service.
     *
     * @param enabled whether tunnels are enabled
     */
    public TunnelServiceImpl(@Value("${hybrick.tunnel.enabled:false}") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public Map<String, Object> list() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enabled", enabled);
        return body;
    }
}
