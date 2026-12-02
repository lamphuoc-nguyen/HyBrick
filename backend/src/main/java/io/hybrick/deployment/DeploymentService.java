package io.hybrick.deployment;

import io.hybrick.common.ApiException;
import io.hybrick.envvar.EnvVarService;
import io.hybrick.project.Project;
import io.hybrick.project.ProjectService;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeploymentService {

    private static final Logger log = LoggerFactory.getLogger(DeploymentService.class);

    private final DeploymentRepository deploymentRepository;
    private final DeploymentStateMachine stateMachine;
    private final ProjectService projectService;
    private final EnvVarService envVarService;

    public DeploymentService(DeploymentRepository deploymentRepository,
                             DeploymentStateMachine stateMachine,
                             ProjectService projectService,
                             EnvVarService envVarService) {
        this.deploymentRepository = deploymentRepository;
        this.stateMachine = stateMachine;
        this.projectService = projectService;
        this.envVarService = envVarService;
    }

    /**
     * Creates a deployment and queues it for the worker.
     *
     * @param projectId project to deploy
     * @return the queued deployment
     */
    @Transactional
    public Deployment enqueue(String projectId) {
        Project project = projectService.require(projectId);
        Deployment deployment = new Deployment(project.getId());
        deployment.setState(DeploymentState.QUEUED);
        Deployment saved = deploymentRepository.save(deployment);
        log.info("Queued deployment {} for project {}", saved.getId(), project.getSlug());
        return saved;
    }

    @Transactional(readOnly = true)
    public Deployment require(String deploymentId) {
        return deploymentRepository.findById(deploymentId)
                .orElseThrow(() -> ApiException.notFound("Deployment", deploymentId));
    }

    @Transactional(readOnly = true)
    public List<Deployment> listByProject(String projectId) {
        projectService.require(projectId);
        return deploymentRepository.findAllByProjectIdOrderByCreatedAtDesc(projectId);
    }

    /**
     * Resolves the environment variables for a deployment.
     *
     * <p>Values are decrypted here because the container runtime needs the plaintext. The result
     * must never be logged.
     */
    @Transactional(readOnly = true)
    public Map<String, String> resolveEnvironment(String projectId) {
        return envVarService.resolveForDeployment(projectId);
    }

    /** Moves a deployment to a new state, validating the transition. */
    @Transactional
    public void transition(Deployment deployment, DeploymentState target) {
        stateMachine.requireTransition(deployment.getState(), target);
        deployment.setState(target);
        deploymentRepository.save(deployment);
    }

    /** Records a failure on a deployment and moves it to {@link DeploymentState#FAILED}. */
    @Transactional
    public void fail(Deployment deployment, String reason) {
        if (deployment.getState().isTerminal()) {
            return;
        }
        deployment.setErrorMessage(reason);
        deployment.setState(DeploymentState.FAILED);
        deploymentRepository.save(deployment);
        log.warn("Deployment {} failed: {}", deployment.getId(), reason);
    }
}
