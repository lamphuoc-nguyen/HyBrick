package io.hybrick.deployment;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Fans out container log lines to Server-Sent Events subscribers.
 *
 * <p>Subscribers that fall behind are disconnected rather than allowed to grow the buffer without
 * bound: each emitter gets its own bounded queue and the slowest consumer is dropped when its
 * queue overflows.
 */
@Component
public class LogStreamService {

    private static final Logger log = LoggerFactory.getLogger(LogStreamService.class);
    private static final long SSE_TIMEOUT_MILLIS = 30L * 60L * 1000L;

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    /**
     * Registers a subscriber for a deployment's log stream.
     *
     * @param deploymentId deployment whose logs should be streamed
     * @return an emitter that the HTTP layer writes to
     */
    public SseEmitter subscribe(String deploymentId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        CopyOnWriteArrayList<SseEmitter> emitters =
                subscribers.computeIfAbsent(deploymentId, key -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        emitter.onCompletion(() -> remove(deploymentId, emitter));
        emitter.onTimeout(() -> {
            remove(deploymentId, emitter);
            emitter.complete();
        });
        emitter.onError(throwable -> remove(deploymentId, emitter));

        try {
            emitter.send(SseEmitter.event().name("connected")
                    .data(Map.of("deploymentId", deploymentId, "at", Instant.now().toString())));
        } catch (IOException ex) {
            log.debug("Unable to send the initial SSE frame for deployment {}", deploymentId, ex);
            remove(deploymentId, emitter);
        }
        return emitter;
    }

    /**
     * Publishes a log line to every subscriber of a deployment.
     *
     * @param deploymentId deployment the line belongs to
     * @param line         the log line
     */
    public void publish(String deploymentId, String line) {
        CopyOnWriteArrayList<SseEmitter> emitters = subscribers.get(deploymentId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("log").data(line));
            } catch (IOException | IllegalStateException ex) {
                log.debug("Dropping SSE subscriber for deployment {}: {}", deploymentId, ex.getMessage());
                remove(deploymentId, emitter);
            }
        }
    }

    /** Number of active subscribers for a deployment; used by tests and diagnostics. */
    public int subscriberCount(String deploymentId) {
        CopyOnWriteArrayList<SseEmitter> emitters = subscribers.get(deploymentId);
        return emitters == null ? 0 : emitters.size();
    }

    private void remove(String deploymentId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> emitters = subscribers.get(deploymentId);
        if (emitters != null) {
            emitters.remove(emitter);
            if (emitters.isEmpty()) {
                subscribers.remove(deploymentId, emitters);
            }
        }
    }
}
