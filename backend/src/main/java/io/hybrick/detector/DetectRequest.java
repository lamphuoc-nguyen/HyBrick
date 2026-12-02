package io.hybrick.detector;

import io.hybrick.project.ProjectLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for asking the detector to classify a source tree.
 *
 * @param sourcePath absolute path on the host to inspect
 */
public record DetectRequest(@NotBlank @Size(max = 1024) String sourcePath) {
}
