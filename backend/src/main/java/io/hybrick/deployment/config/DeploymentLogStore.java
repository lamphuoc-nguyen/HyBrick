package io.hybrick.deployment.config;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * In-memory log store for deployment logs.
 *
 * <p>Each deployment has its own append-only log buffer. SSE subscribers receive the existing
 * backlog on connect, then stream new lines as they are appended. The store is thread-safe and
 * requires no external dependency, so it works in tests without a Docker daemon or database.
 *
 * <p>This is intentionally a short-lived, non-durable store: log lines live only for the lifetime
 * of the process. A production deployment would ship logs to a persistent store.
 */
@Component
public class DeploymentLogStore {

    private final ConcurrentHashMap<UUID, List<String>> backlog = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    /**
     * Appends a log line to a deployment's buffer and fans it out to connected SSE clients.
     *
     * @param deploymentId the deployment the line belongs to
     * @param line         the log line to append
     */
    public void append(UUID deploymentId, String line) {
        String formatted = "[" + Instant.now().toString() + "] " + line;
        backlog.computeIfAbsent(deploymentId, k -> new CopyOnWriteArrayList<>()).add(formatted);
        List<SseEmitter> emitterList = emitters.get(deploymentId);
        if (emitterList == null) {
            return;
        }
        emitterList.forEach(emitter -> send(emitter, formatted));
    }

    /**
     * Returns all log lines for a deployment, or an empty list if none have been recorded.
     */
    public List<String> getLogs(UUID deploymentId) {
        List<String> lines = backlog.get(deploymentId);
        return lines == null ? List.of() : List.copyOf(lines);
    }

    /**
     * Registers a new SSE emitter for a deployment and sends the existing backlog.
     *
     * @param deploymentId the deployment to stream logs for
     * @return an emitter that streams log lines as text/event-stream
     */
    public SseEmitter subscribe(UUID deploymentId) {
        SseEmitter emitter = new SseEmitter(0L);
        List<String> lines = getLogs(deploymentId);
        for (String line : lines) {
            send(emitter, line);
        }
        emitters.computeIfAbsent(deploymentId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> removeEmitter(deploymentId, emitter));
        emitter.onTimeout(() -> removeEmitter(deploymentId, emitter));
        return emitter;
    }

    private void removeEmitter(UUID deploymentId, SseEmitter emitter) {
        List<SseEmitter> emitterList = emitters.get(deploymentId);
        if (emitterList != null) {
            emitterList.remove(emitter);
            if (emitterList.isEmpty()) {
                emitters.remove(deploymentId);
            }
        }
    }

    private static void send(SseEmitter emitter, String data) {
        try {
            emitter.send(SseEmitter.event().data(data));
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }
}
