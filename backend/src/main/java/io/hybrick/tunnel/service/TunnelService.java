package io.hybrick.tunnel.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Business logic for tunnel capability reporting.
 *
 * <p>Service layer owns the tunnel enabled/disabled state. Controllers remain thin.
 */
public interface TunnelService {

    /**
     * Returns the tunnel capability and current sessions.
     *
     * @return a map always containing {@code enabled}; when disabled, no further keys are present
     */
    Map<String, Object> list();
}
