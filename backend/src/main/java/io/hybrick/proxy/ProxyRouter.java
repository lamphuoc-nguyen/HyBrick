package io.hybrick.proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Tracks which host port each project slug is routed to.
 *
 * <p>The proxy layer is deliberately dumb: it knows the slug-to-port mapping and nothing about
 * deployments. That keeps the routing state consistent even when a deployment fails halfway.
 */
@Component
public class ProxyRouter {

    private static final Logger log = LoggerFactory.getLogger(ProxyRouter.class);

    private final Map<String, Integer> routes = new ConcurrentHashMap<>();

    /**
     * Points a slug at a host port.
     *
     * @param slug     project slug
     * @param hostPort published port on the host
     */
    public void route(String slug, int hostPort) {
        routes.put(slug, hostPort);
        log.info("Routing slug {} to 127.0.0.1:{}", slug, hostPort);
    }

    /**
     * Removes the route for a slug.
     *
     * @param slug project slug
     */
    public void remove(String slug) {
        if (routes.remove(slug) != null) {
            log.info("Removed route for slug {}", slug);
        }
    }

    /** Returns the port a slug is routed to, or {@code null} when it has no route. */
    public Integer portFor(String slug) {
        return routes.get(slug);
    }

    /** Returns a snapshot of all active routes. */
    public Map<String, Integer> routes() {
        return Map.copyOf(routes);
    }

    /** Returns the active routes sorted by slug, for deterministic config rendering. */
    public List<Map.Entry<String, Integer>> sortedRoutes() {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(routes.entrySet());
        entries.sort(Map.Entry.comparingByKey());
        return entries;
    }
}
