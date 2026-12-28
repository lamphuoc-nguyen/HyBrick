package io.hybrick.docker.service.impl;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.BuildImageResultCallback;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.PingCmd;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.core.command.LogContainerResultCallback;
import com.github.dockerjava.zerodep.ZerodepDockerHttpClient;
import io.hybrick.docker.config.DockerException;
import io.hybrick.docker.service.DockerService;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "hybrick.docker", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class DockerServiceImpl implements DockerService {

    private final String socketPath;
    private final String imagePrefix;
    private final String network;
    private final long buildTimeoutMillis;

    private volatile DockerClient client;

    /**
     * Creates the Docker service.
     *
     * @param socketPath          path to the Docker socket
     * @param imagePrefix         prefix applied to built image tags
     * @param network             Docker network to attach containers to
     * @param buildTimeoutMinutes maximum build time in minutes
     */
    public DockerServiceImpl(@Value("${hybrick.docker.socket-path:/var/run/docker.sock}") String socketPath,
                             @Value("${hybrick.image-prefix:hybrick}") String imagePrefix,
                             @Value("${hybrick.docker.network:bridge}") String network,
                             @Value("${hybrick.docker.build-timeout-minutes:20}") int buildTimeoutMinutes) {
        this.socketPath = Objects.requireNonNull(socketPath);
        this.imagePrefix = Objects.requireNonNull(imagePrefix);
        this.network = Objects.requireNonNull(network);
        this.buildTimeoutMillis = TimeUnit.MINUTES.toMillis(buildTimeoutMinutes);
    }

    private DockerClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    DefaultDockerClientConfig config = new DefaultDockerClientConfig.Builder()
                            .withDockerHost("unix://" + socketPath)
                            .build();
                    client = DockerClientImpl.getInstance(config,
                            new ZerodepDockerHttpClient.Builder()
                                    .dockerHost(java.net.URI.create("unix://" + socketPath))
                                    .build());
                }
            }
        }
        return client;
    }

    @Override
    public boolean isAvailable() {
        try {
            client().pingCmd().exec();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String buildImage(Path sourcePath, String dockerfilePath, String imageTag) {
        try {
            final BuildImageResultCallback callback = new BuildImageResultCallback();
            client().buildImageCmd()
                    .withBaseDirectory(sourcePath.toFile())
                    .withDockerfilePath(dockerfilePath)
                    .withTag(imageTag)
                    .exec(callback);
            String imageId = callback.awaitImageId(buildTimeoutMillis, TimeUnit.MILLISECONDS);
            if (imageId == null || imageId.isBlank()) {
                throw new DockerException("Build completed but no image ID returned for " + imageTag);
            }
            return imageId;
        } catch (Exception e) {
            throw new DockerException("Failed to build image " + imageTag, e);
        }
    }

    @Override
    public String runContainer(String imageTag, String containerName, int containerPort,
                               int hostPort, Map<String, String> env, long memoryLimitMb,
                               double cpuCores) {
        try {
            ExposedPort exposedPort = ExposedPort.tcp(containerPort);
            Ports.Binding binding = Ports.Binding.bindIpAndPort("0.0.0.0", hostPort);
            Ports portBindings = new Ports();
            portBindings.bind(exposedPort, binding);

            PortBinding portBinding = new PortBinding(binding, exposedPort);
            List<PortBinding> portBindingsList = new ArrayList<>();
            portBindingsList.add(portBinding);

            List<String> envList = env.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.toList());

            HostConfig hostConfig = HostConfig.newHostConfig()
                    .withPortBindings(portBindingsList)
                    .withMemory(memoryLimitMb * 1024 * 1024L)
                    .withCpuPeriod(100_000L)
                    .withCpuQuota((long) (cpuCores * 100_000L))
                    .withNetworkMode(network);

            CreateContainerCmd cmd = client().createContainerCmd(imageTag)
                    .withName(containerName)
                    .withExposedPorts(exposedPort)
                    .withHostConfig(hostConfig)
                    .withEnv(envList);

            CreateContainerResponse response = cmd.exec();
            client().startContainerCmd(response.getId()).exec();
            return response.getId();
        } catch (Exception e) {
            throw new DockerException("Failed to run container " + containerName, e);
        }
    }

    @Override
    public void stopContainer(String containerId) {
        try {
            client().stopContainerCmd(containerId).exec();
        } catch (Exception e) {
            throw new DockerException("Failed to stop container " + containerId, e);
        }
    }

    @Override
    public void removeContainer(String containerId) {
        try {
            client().removeContainerCmd(containerId).exec();
        } catch (Exception e) {
            throw new DockerException("Failed to remove container " + containerId, e);
        }
    }

    @Override
    public List<String> streamLogs(String containerId) {
        try {
            final List<String> lines = new ArrayList<>();
            LogContainerResultCallback callback = new LogContainerResultCallback() {
                @Override
                public void onNext(Frame item) {
                    byte[] payload = item.getPayload();
                    if (payload != null && payload.length > 0) {
                        lines.add(new String(payload));
                    }
                }
            };
            client().logContainerCmd(containerId)
                    .withStdOut(true)
                    .withStdErr(true)
                    .withFollowStream(false)
                    .exec(callback)
                    .awaitCompletion();
            return lines;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DockerException("Log streaming interrupted", e);
        } catch (Exception e) {
            throw new DockerException("Failed to read logs for container " + containerId, e);
        }
    }
}
