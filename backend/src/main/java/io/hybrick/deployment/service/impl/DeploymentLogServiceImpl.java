package io.hybrick.deployment.service.impl;

import io.hybrick.common.config.ApiException;
import io.hybrick.deployment.repository.DeploymentRepository;
import io.hybrick.deployment.config.DeploymentLogStore;
import java.util.UUID;

import io.hybrick.deployment.service.DeploymentLogService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Default implementation of {@link DeploymentLogService}.
 *
 * <p>Checks deployment existence against the repository and delegates SSE subscription to the
 * in-memory log store.
 */
@Service
@Transactional(readOnly = true)
public class DeploymentLogServiceImpl implements DeploymentLogService {

    private final DeploymentRepository deployments;
    private final DeploymentLogStore logStore;

    /**
     * Creates the service.
     *
     * @param deployments deployment repository
     * @param logStore    in-memory deployment log store
     */
    public DeploymentLogServiceImpl(DeploymentRepository deployments,
                                    DeploymentLogStore logStore) {
        this.deployments = deployments;
        this.logStore = logStore;
    }

    @Override
    public boolean exists(UUID id) {
        return deployments.existsById(id);
    }

    @Override
    public SseEmitter subscribe(UUID id) {
        if (!exists(id)) {
            throw new ApiException("Deployment not found: " + id, HttpStatus.NOT_FOUND);
        }
        return logStore.subscribe(id);
    }
}
