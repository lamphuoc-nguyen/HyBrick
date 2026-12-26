package io.hybrick.deployment.service;

import io.hybrick.deployment.DeploymentRepository;
import io.hybrick.deployment.DeploymentLogStore;
import java.util.UUID;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Business logic for deployment log access.
 *
 * <p>Service layer owns the existence check and SSE subscription for deployment logs.
 */
public interface DeploymentLogService {

    /**
     * Checks whether a deployment exists.
     */
    boolean exists(UUID id);

    /**
     * Subscribes to SSE log streaming for a deployment.
     */
    SseEmitter subscribe(UUID id);
}
