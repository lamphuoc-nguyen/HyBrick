package io.hybrick.proxy;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes the current proxy routing table and lets operators force a reload.
 */
@RestController
@RequestMapping("/api/v1/proxy")
public class ProxyController {

    private final ProxyRouter proxyRouter;
    private final ProxyConfigManager configManager;
    private final ProxyProperties properties;

    public ProxyController(ProxyRouter proxyRouter, ProxyConfigManager configManager,
                           ProxyProperties properties) {
        this.proxyRouter = proxyRouter;
        this.configManager = configManager;
        this.properties = properties;
    }

    @GetMapping("/routes")
    public Map<String, Object> routes() {
        List<Map<String, Object>> routes = proxyRouter.sortedRoutes().stream()
                .map(entry -> Map.<String, Object>of(
                        "slug", entry.getKey(),
                        "port", entry.getValue(),
                        "hostname", properties.hostnameFor(entry.getKey())))
                .toList();
        return Map.of(
                "enabled", properties.enabled(),
                "baseDomain", properties.publicBaseDomain(),
                "routes", routes);
    }

    @PostMapping("/reload")
    public Map<String, Object> reload() {
        boolean applied = configManager.apply();
        return Map.of("applied", applied);
    }
}
