package io.hybrick.deployment;

import io.hybrick.project.ProjectService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1")
public class DeploymentController {

    private final DeploymentService deploymentService;
    private final DeploymentWorker deploymentWorker;
    private final LogStreamService logStreamService;
    private final ProjectService projectService;

    public DeploymentController(DeploymentService deploymentService,
                                DeploymentWorker deploymentWorker,
                                LogStreamService logStreamService,
                                ProjectService projectService) {
        this.deploymentService = deploymentService;
        this.deploymentWorker = deploymentWorker;
        this.logStreamService = logStreamService;
        this.projectService = projectService;
    }

    @PostMapping("/projects/{projectId}/deployments")
    public DeploymentResponse deploy(@PathVariable String projectId) {
        return DeploymentResponse.from(deploymentService.enqueue(projectId));
    }

    @GetMapping("/projects/{projectId}/deployments")
    public List<DeploymentResponse> list(@PathVariable String projectId) {
        return deploymentService.listByProject(projectId).stream()
                .map(DeploymentResponse::from)
                .toList();
    }

    @GetMapping("/deployments/{deploymentId}")
    public DeploymentResponse get(@PathVariable String deploymentId) {
        return DeploymentResponse.from(deploymentService.require(deploymentId));
    }

    @PostMapping("/deployments/{deploymentId}/stop")
    public DeploymentResponse stop(@PathVariable String deploymentId) {
        deploymentWorker.stop(deploymentId);
        return DeploymentResponse.from(deploymentService.require(deploymentId));
    }

    @GetMapping("/deployments/{deploymentId}/logs")
    public SseEmitter streamLogs(@PathVariable String deploymentId) {
        deploymentService.require(deploymentId);
        return logStreamService.subscribe(deploymentId);
    }
}
