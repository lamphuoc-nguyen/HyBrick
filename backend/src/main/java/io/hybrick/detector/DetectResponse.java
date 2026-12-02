package io.hybrick.detector;

import java.util.List;

/**
 * Result of a detection request.
 *
 * @param language   detected language
 * @param markers    marker files that were found
 * @param port       suggested container port for the detected language
 * @param dockerfile generated Dockerfile source
 */
public record DetectResponse(
        String language,
        List<String> markers,
        int port,
        String dockerfile) {
}
