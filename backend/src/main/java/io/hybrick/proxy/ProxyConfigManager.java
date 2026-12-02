package io.hybrick.proxy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Writes the nginx configuration and reloads nginx safely.
 *
 * <p>The reload sequence is deliberately cautious:
 * <ol>
 *   <li>Render the configuration into a temporary file next to the target.</li>
 *   <li>Keep a backup of the file that is currently live.</li>
 *   <li>Move the new file into place atomically. This only touches the file on
 *       disk; the running nginx keeps serving the configuration it already
 *       loaded, so nothing breaks if the new file turns out to be invalid.</li>
 *   <li>Validate the whole configuration with {@code nginx -t}.</li>
 *   <li>Reload. If either the validation or the reload fails, restore the
 *       backup and leave the running nginx untouched.</li>
 * </ol>
 *
 * <p>Validation happens after the atomic move rather than before it because
 * {@code nginx -t} validates an entire configuration directory: a staging file
 * that is not part of the include pattern would not be checked at all.
 */
@Component
public class ProxyConfigManager {

    private static final Logger log = LoggerFactory.getLogger(ProxyConfigManager.class);
    private static final String CONFIG_FILE_NAME = "hybrick-projects.conf";
    private static final long COMMAND_TIMEOUT_SECONDS = 30L;

    private final ProxyRouter proxyRouter;
    private final ProxyProperties properties;
    private final NginxConfigRenderer renderer;

    public ProxyConfigManager(ProxyRouter proxyRouter, ProxyProperties properties,
                              NginxConfigRenderer renderer) {
        this.proxyRouter = proxyRouter;
        this.properties = properties;
        this.renderer = renderer;
    }

    /**
     * Regenerates the nginx configuration and reloads nginx.
     *
     * @return {@code true} when the configuration was written and nginx reloaded
     */
    public boolean apply() {
        if (!properties.enabled()) {
            log.debug("Proxy management is disabled; skipping configuration update");
            return false;
        }

        Path configDir = Paths.get(properties.configDir());
        Path target = configDir.resolve(CONFIG_FILE_NAME);
        Path staging = configDir.resolve(CONFIG_FILE_NAME + ".tmp");
        Path backup = configDir.resolve(CONFIG_FILE_NAME + ".bak");

        String rendered = renderer.render(proxyRouter.sortedRoutes(), properties::hostnameFor,
                properties.upstreamHost());

        try {
            Files.createDirectories(configDir);
            Files.writeString(staging, rendered, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new ProxyException("Unable to stage the nginx configuration at " + staging, ex);
        }

        boolean hadPrevious = Files.exists(target);
        try {
            if (hadPrevious) {
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            throw new ProxyException("Unable to install the nginx configuration at " + target, ex);
        }

        if (validate()) {
            if (reload()) {
                log.info("Reloaded nginx with {} route(s)", proxyRouter.routes().size());
                return true;
            }
            log.warn("nginx reload failed; the previous configuration was restored");
        } else {
            log.warn("The generated nginx configuration is invalid; nginx was not reloaded");
        }

        rollback(target, backup, hadPrevious);
        throw new ProxyException(
                "The nginx configuration could not be applied; the previous configuration was restored");
    }

    /**
     * Validates the nginx configuration.
     *
     * @return {@code true} when the configuration is valid
     */
    private boolean validate() {
        CommandResult result = run(properties.validateCommand());
        if (!result.success()) {
            log.warn("nginx configuration validation failed:\n{}", result.output());
        }
        return result.success();
    }

    /** Reloads nginx, returning {@code true} on success. */
    private boolean reload() {
        CommandResult result = run(properties.reloadCommand());
        if (!result.success()) {
            log.warn("nginx reload failed:\n{}", result.output());
        }
        return result.success();
    }

    /** Restores the previous configuration. */
    private void rollback(Path target, Path backup, boolean hadPrevious) {
        try {
            if (hadPrevious) {
                Files.copy(backup, target, StandardCopyOption.REPLACE_EXISTING);
                log.warn("Restored the previous nginx configuration from {}", backup);
            } else {
                Files.deleteIfExists(target);
                log.warn("Removed the nginx configuration after a failed apply");
            }
        } catch (IOException ex) {
            log.error("Unable to restore the previous nginx configuration", ex);
        }
    }

    /** Runs a shell command and captures its combined output. */
    private CommandResult run(String command) {
        try {
            Process process = new ProcessBuilder("sh", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            String output = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            boolean finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new CommandResult(false, output + "\ncommand timed out");
            }
            return new CommandResult(process.exitValue() == 0, output);
        } catch (IOException ex) {
            return new CommandResult(false, "failed to execute command: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new CommandResult(false, "interrupted while waiting for command");
        }
    }

    /** Result of an executed shell command. */
    private record CommandResult(boolean success, String output) {
    }
}
