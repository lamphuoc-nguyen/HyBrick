package io.hybrick.proxy.service.impl;

import io.hybrick.proxy.config.NginxConfigRenderer;
import io.hybrick.proxy.config.ProxyException;
import io.hybrick.proxy.service.ProxyService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link ProxyService}.
 *
 * <p>Writes one nginx config file per registered route into the configured config directory,
 * then validates and reloads nginx using operator-configured commands. External commands are
 * invoked with fixed argument vectors — never through a shell.
 */
@Service
public class ProxyServiceImpl implements ProxyService {

    private final NginxConfigRenderer renderer;
    private final Path configDir;
    private final String publicBaseDomain;
    private final String upstreamHost;
    private final List<String> validateCommand;
    private final List<String> reloadCommand;

    private final Map<String, Integer> routes = new LinkedHashMap<>();

    /**
     * Creates the service.
     *
     * @param renderer           nginx config renderer
     * @param configDir          directory to write nginx config files into
     * @param publicBaseDomain   base domain for route server names
     * @param upstreamHost       host passed to proxy_pass
     * @param validateCommand    command to validate nginx config (fixed argument vector)
     * @param reloadCommand      command to reload nginx (fixed argument vector)
     */
    public ProxyServiceImpl(NginxConfigRenderer renderer,
                            @Value("${hybrick.proxy.config-dir:/etc/nginx/conf.d}") Path configDir,
                            @Value("${hybrick.proxy.public-base-domain:localhost}") String publicBaseDomain,
                            @Value("${hybrick.proxy.upstream-host:127.0.0.1}") String upstreamHost,
                            @Value("${hybrick.proxy.validate-command:nginx -t}") List<String> validateCommand,
                            @Value("${hybrick.proxy.reload-command:nginx -s reload}") List<String> reloadCommand) {
        this.renderer = renderer;
        this.configDir = configDir;
        this.publicBaseDomain = publicBaseDomain;
        this.upstreamHost = upstreamHost;
        this.validateCommand = validateCommand;
        this.reloadCommand = reloadCommand;
    }

    @Override
    public void registerRoute(String slug, int port) {
        routes.put(slug, port);
        writeConfigFile(slug, port);
    }

    @Override
    public void removeRoute(String slug) {
        routes.remove(slug);
        Path configFile = configDir.resolve(slug + ".conf");
        try {
            Files.deleteIfExists(configFile);
        } catch (IOException e) {
            throw new ProxyException("Failed to remove config file for route: " + slug, e);
        }
    }

    @Override
    public void validateAndReload() {
        runCommand(validateCommand, "validate");
        runCommand(reloadCommand, "reload");
    }

    @Override
    public String render(List<Map.Entry<String, Integer>> routes,
                         Function<String, String> nameMapper,
                         String upstreamHost) {
        return renderer.render(routes, nameMapper, upstreamHost);
    }

    private void writeConfigFile(String slug, int port) {
        String serverName = slug + "." + publicBaseDomain;
        String config = renderer.render(
                List.of(Map.entry(slug, port)),
                s -> serverName,
                upstreamHost);
        Path configFile = configDir.resolve(slug + ".conf");
        try {
            Files.createDirectories(configDir);
            Files.writeString(configFile, config);
        } catch (IOException e) {
            throw new ProxyException("Failed to write config file for route: " + slug, e);
        }
    }

    private void runCommand(List<String> command, String action) {
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                String output = readOutput(process);
                throw new ProxyException(action + " command failed (exit " + exitCode + "): " + output);
            }
        } catch (IOException e) {
            throw new ProxyException(action + " command could not be started", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProxyException(action + " command was interrupted", e);
        }
    }

    private String readOutput(Process process) {
        try {
            return new String(process.getInputStream().readAllBytes());
        } catch (IOException e) {
            return "<unable to read output>";
        }
    }

    /**
     * Returns all registered routes as map entries.
     */
    List<Map.Entry<String, Integer>> getRoutes() {
        return new ArrayList<>(routes.entrySet());
    }
}
