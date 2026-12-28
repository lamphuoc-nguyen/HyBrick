package io.hybrick.envvar.service;

import io.hybrick.envvar.config.EnvVarResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Business logic for project environment variables.
 *
 * <p>Service layer owns encryption of secret values, masking on read, and persistence of
 * {@link EnvVariable} entities. Controllers remain thin.
 */
public interface EnvVarService {

    /**
     * Replaces all environment variables for a project. Secret values are encrypted before
     * storage.
     *
     * @param projectId the owning project
     * @param request   each entry carries key, value and secret flag
     * @return the stored variables (secrets masked)
     */
    List<EnvVarResponse> put(UUID projectId, List<Map<String, Object>> request);

    /**
     * Returns all environment variables for a project. Secret values are masked.
     *
     * @param projectId the owning project
     * @return the variables (secret values masked as "********")
     */
    List<EnvVarResponse> get(UUID projectId);
}
