package io.hybrick.proxy.service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Business logic for nginx proxy configuration rendering.
 *
 * <p>Service layer wraps {@link NginxConfigRenderer} to produce server blocks for routes.
 */
public interface ProxyService {

    /**
     * Renders an nginx snippet containing one server block per route.
     *
     * @return an nginx configuration string; never blank
     */
    String render(List<Map.Entry<String, Integer>> routes,
                  Function<String, String> nameMapper,
                  String upstreamHost);
}
