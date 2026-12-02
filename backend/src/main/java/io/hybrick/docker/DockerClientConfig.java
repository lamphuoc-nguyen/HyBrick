package io.hybrick.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.model.Info;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.transport.DockerHttpClient;
import com.github.dockerjava.zerodep.ZerodepDockerHttpClient;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.lang.reflect.Proxy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the Docker Engine client used by the control plane.
 *
 * <p>HyBrick talks to the Engine over the unix socket exposed at
 * {@code /var/run/docker.sock}. Mounting that socket into the control plane container is a
 * deliberate trust decision: the control plane can control every container on the host. See
 * {@code docs/architecture.md} for the threat model.
 */
@Configuration
public class DockerClientConfig {

    private static final Logger log = LoggerFactory.getLogger(DockerClientConfig.class);

    /**
     * The real client, used when the Docker integration is enabled.
     */
    @Bean
    @ConditionalOnProperty(prefix = "hybrick.docker", name = "enabled", havingValue = "true",
            matchIfMissing = true)
    public DockerClient dockerClient(DockerProperties properties) {
        DefaultDockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder()
                .withDockerHost("unix://" + properties.normalizedSocketPath())
                .build();

        DockerHttpClient httpClient = new ZerodepDockerHttpClient.Builder()
                .dockerHost(config.getDockerHost())
                .build();

        DockerClient client = DockerClientImpl.getInstance(config, httpClient);
        try {
            Info info = client.infoCmd().exec();
            log.info("Connected to Docker Engine {} ({} containers)",
                    info.getServerVersion(), info.getContainers());
        } catch (RuntimeException ex) {
            log.warn("Could not reach the Docker Engine at {}. Deployments will fail until it becomes available.",
                    properties.normalizedSocketPath(), ex);
        }
        return client;
    }

    /**
     * A stand-in used when the Docker integration is switched off.
     *
     * <p>Every method throws, so a deployment attempt fails with a clear message instead of
     * silently doing nothing. The proxy keeps this class free of a hand-written stub for the
     * roughly seventy methods of the {@link DockerClient} interface.
     */
    @Bean
    @ConditionalOnProperty(prefix = "hybrick.docker", name = "enabled", havingValue = "false")
    public DockerClient disabledDockerClient() {
        log.warn("The Docker integration is disabled. Deployments will fail with an explanatory error.");
        return (DockerClient) Proxy.newProxyInstance(
                DockerClient.class.getClassLoader(),
                new Class<?>[]{DockerClient.class},
                (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) {
                        return "DisabledDockerClient";
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    throw new UnsupportedOperationException(
                            "The Docker integration is disabled (hybrick.docker.enabled=false)");
                });
    }

    @Bean
    public DockerHealthIndicator dockerHealthIndicator(DockerClient dockerClient) {
        return new DockerHealthIndicator(dockerClient);
    }

    /** Reports Docker Engine reachability as a health contributor. */
    public static class DockerHealthIndicator {

        private final DockerClient dockerClient;

        DockerHealthIndicator(DockerClient dockerClient) {
            this.dockerClient = dockerClient;
        }

        public boolean isHealthy() {
            try {
                dockerClient.pingCmd().exec();
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        }

        @PreDestroy
        void close() {
            try {
                dockerClient.close();
            } catch (IOException ignored) {
                // The client is closed on shutdown; failures here are not actionable.
            }
        }
    }
}
