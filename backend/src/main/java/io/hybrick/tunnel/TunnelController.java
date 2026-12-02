package io.hybrick.tunnel;

import io.hybrick.deployment.Deployment;
import io.hybrick.deployment.DeploymentService;
import io.hybrick.deployment.DeploymentState;
import io.hybrick.common.ApiException;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class TunnelController {

    private final TunnelService tunnelService;
    private final DeploymentService deploymentService;
    private final TunnelProperties properties;

    public TunnelController(TunnelService tunnelService, DeploymentService deploymentService,
                            TunnelProperties properties) {
        this.tunnelService = tunnelService;
        this.deploymentService = deploymentService;
        this.properties = properties;
    }

    @PostMapping("/projects/{projectId}/tunnel")
    public TunnelResponse open(@PathVariable String projectId) {
        Deployment deployment = deploymentService.listByProject(projectId).stream()
                .filter(candidate -> candidate.getState() == DeploymentState.RUNNING)
                .findFirst()
                .orElseThrow(() -> ApiException.conflict(
                        "The project has no running deployment to expose"));

        String localUrl = "http://127.0.0.1:" + deployment.getHostPort();
        Tunnel tunnel = tunnelService.open(projectId, deployment.getId(), localUrl);
        return TunnelResponse.from(tunnel);
    }

    @GetMapping("/tunnels")
    public Map<String, Object> list() {
        List<TunnelResponse> tunnels = tunnelService.active().values().stream()
                .map(TunnelResponse::from)
                .toList();
        return Map.of(
                "enabled", properties.enabled(),
                "active", tunnelService.activeCount(),
                "maxActive", properties.maxActive(),
                "ttlMinutes", properties.ttlMinutes(),
                "tunnels", tunnels);
    }

    @DeleteMapping("/tunnels/{tunnelId}")
    public TunnelResponse close(@PathVariable String tunnelId) {
        tunnelService.close(tunnelId);
        return TunnelResponse.from(tunnelService.require(tunnelId));
    }
}
