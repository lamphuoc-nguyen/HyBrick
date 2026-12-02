package io.hybrick.proxy;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the nginx reverse proxy integration.
 *
 * @param enabled        whether HyBrick manages an nginx configuration at all
 * @param configDir      directory holding the generated configuration files
 * @param publicBaseDomain domain used to build public hostnames
 * @param reloadCommand  command used to reload nginx after a configuration change
 * @param validateCommand command used to validate the configuration before reloading
 * @param upstreamHost   host the generated upstream blocks point at
 */
@ConfigurationProperties(prefix = "hybrick.proxy")
public record ProxyProperties(
        boolean enabled,
        String configDir,
        String publicBaseDomain,
        String reloadCommand,
        String validateCommand,
        String upstreamHost) {

    public ProxyProperties {
        if (configDir == null || configDir.isBlank()) {
            configDir = "/etc/nginx/conf.d";
        }
        if (publicBaseDomain == null || publicBaseDomain.isBlank()) {
            publicBaseDomain = "localhost";
        }
        if (reloadCommand == null || reloadCommand.isBlank()) {
            reloadCommand = "nginx -s reload";
        }
        if (validateCommand == null || validateCommand.isBlank()) {
            validateCommand = "nginx -t";
        }
        if (upstreamHost == null || upstreamHost.isBlank()) {
            upstreamHost = "127.0.0.1";
        }
    }

    /** Builds the public hostname for a project slug. */
    public String hostnameFor(String slug) {
        return slug + "." + publicBaseDomain;
    }
}
