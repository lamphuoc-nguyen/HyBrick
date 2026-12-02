package io.hybrick;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the HyBrick control plane.
 *
 * <p>The application bundles three responsibilities that share one runtime but can be split
 * horizontally later:
 * <ul>
 *   <li>Control plane &mdash; REST API, project/env-var management, proxy configuration.</li>
 *   <li>Worker &mdash; a polling deployment worker that owns the build/run lifecycle.</li>
 *   <li>Log streaming &mdash; Server-Sent Events endpoint fed by container log pumps.</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class HyBrickApplication {

    public static void main(String[] args) {
        SpringApplication.run(HyBrickApplication.class, args);
    }
}
