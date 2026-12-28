package io.hybrick.proxy.service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Business logic for nginx proxy configuration rendering and reloading.
 *
 * <p>Service layer wraps {@link io.hybrick.proxy.config.NginxConfigRenderer} to produce server
 * blocks for routes, writes them to the nginx config directory, and validates/reloads nginx.
 */
public interface ProxyService {

    /**
     * Registers a route for a project slug and container port.
     *
     * @param slug     the project slug (used as server name and config filename)
     * @param port     the container port the route forwards to
     * @throws ProxyException if the config file cannot be written
     */
    void registerRoute(String slug, int port);

    /**
     * Removes a route for a project slug.
     *
     * @param slug the project slug whose config file should be removed
     * @throws ProxyException if the config file cannot be removed
     */
    void removeRoute(String slug);

    /**
     * Validates the nginx configuration and reloads nginx if validation succeeds.
     *
     * @throws ProxyException if validation fails or reload fails
     */
    void validateAndReload();

    /**
     * Renders the full nginx configuration for all registered routes.
     *
     * @return an nginx configuration string; never blank
     */
    String render(List<Map.Entry<String, Integer>> routes,
                  Function<String, String> nameMapper,
                  String upstreamHost);
}
