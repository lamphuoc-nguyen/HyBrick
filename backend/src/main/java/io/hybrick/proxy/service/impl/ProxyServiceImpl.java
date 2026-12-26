package io.hybrick.proxy.service.impl;

import io.hybrick.proxy.config.NginxConfigRenderer;
import io.hybrick.proxy.service.ProxyService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link ProxyService}.
 *
 * <p>Delegates to {@link NginxConfigRenderer}. Buffering is disabled so Server-Sent Events
 * stream through without being held back, and the read timeout is generous to accommodate
 * long-lived connections.
 */
@Service
public class ProxyServiceImpl implements ProxyService {

    private final NginxConfigRenderer renderer;

    /**
     * Creates the service.
     *
     * @param renderer nginx config renderer
     */
    public ProxyServiceImpl(NginxConfigRenderer renderer) {
        this.renderer = renderer;
    }

    @Override
    public String render(List<Map.Entry<String, Integer>> routes,
                         Function<String, String> nameMapper,
                         String upstreamHost) {
        return renderer.render(routes, nameMapper, upstreamHost);
    }
}
