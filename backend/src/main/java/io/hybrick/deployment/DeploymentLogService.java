package io.hybrick.deployment;

import java.util.UUID;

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
    org.springframework.web.servlet.mvc.method.annotation.SseEmitter subscribe(UUID id);
}
