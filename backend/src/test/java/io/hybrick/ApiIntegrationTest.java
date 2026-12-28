package io.hybrick;

import static org.assertj.core.api.Assertions.assertThat;

import io.hybrick.envvar.config.EnvVarResponse;
import io.hybrick.project.entity.ProjectResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "hybrick.docker.enabled=false",
        "hybrick.master-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "hybrick.tunnel.enabled=false",
        "hybrick.proxy.enabled=false",
        "hybrick.worker.poll-interval-ms=3600000",
        // An in-memory database keeps the test hermetic and repeatable across runs.
        "spring.datasource.url=jdbc:h2:mem:hybrick-test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ApiIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void healthEndpointReportsUp() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/actuator/health", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("status", "UP");
    }

    @Test
    void projectLifecycleWorksEndToEnd() {
        // Create.
        Map<String, Object> createBody = Map.of(
                "name", "Demo App",
                "slug", "demo-app",
                "sourcePath", System.getProperty("java.io.tmpdir"),
                "cpuCores", 0.5,
                "memoryLimitMb", 256);

        ResponseEntity<ProjectResponse> created = restTemplate.postForEntity("/api/v1/projects",
                createBody, ProjectResponse.class);

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        ProjectResponse project = created.getBody();
        assertThat(project).isNotNull();
        assertThat(project.id()).isNotBlank();
        assertThat(project.slug()).isEqualTo("demo-app");
        assertThat(project.cpuCores()).isEqualTo(0.5);
        assertThat(project.memoryLimitMb()).isEqualTo(256);

        // Duplicate slug is rejected.
        ResponseEntity<String> duplicate = restTemplate.postForEntity("/api/v1/projects",
                createBody, String.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Read back.
        ResponseEntity<ProjectResponse> fetched = restTemplate.getForEntity(
                "/api/v1/projects/" + project.id(), ProjectResponse.class);
        assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(fetched.getBody().name()).isEqualTo("Demo App");

        // Update.
        ResponseEntity<ProjectResponse> updated = restTemplate.exchange(
                "/api/v1/projects/" + project.id(), HttpMethod.PATCH,
                new HttpEntity<>(Map.of("name", "Renamed"), jsonHeaders()), ProjectResponse.class);
        assertThat(updated.getBody().name()).isEqualTo("Renamed");

        // Delete.
        ResponseEntity<Void> deleted = restTemplate.exchange(
                "/api/v1/projects/" + project.id(), HttpMethod.DELETE,
                HttpEntity.EMPTY, Void.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void secretEnvVarsAreEncryptedAndMasked() {
        Map<String, Object> createBody = Map.of(
                "name", "Secret App",
                "slug", "secret-app",
                "sourcePath", System.getProperty("java.io.tmpdir"));
        ProjectResponse project = restTemplate.postForEntity("/api/v1/projects", createBody,
                ProjectResponse.class).getBody();
        assertThat(project).isNotNull();

        List<Map<String, Object>> vars = List.of(
                Map.of("key", "DATABASE_URL", "value", "postgres://user:pass@db/app", "secret", true),
                Map.of("key", "LOG_LEVEL", "value", "debug", "secret", false));
        ResponseEntity<List> put = restTemplate.exchange(
                "/api/v1/projects/" + project.id() + "/env-vars", HttpMethod.PUT,
                new HttpEntity<>(vars, jsonHeaders()), List.class);
        assertThat(put.getStatusCode()).isEqualTo(HttpStatus.OK);

        List<Map<String, Object>> stored = restTemplate.getForEntity(
                "/api/v1/projects/" + project.id() + "/env-vars", List.class).getBody();
        assertThat(stored).isNotNull();
        assertThat(stored).hasSize(2);

        Map<String, Object> secret = stored.stream()
                .filter(entry -> "DATABASE_URL".equals(entry.get("key")))
                .findFirst()
                .orElseThrow();
        assertThat(secret.get("value")).isEqualTo("********");
        assertThat(secret.get("masked")).isEqualTo(true);

        Map<String, Object> plain = stored.stream()
                .filter(entry -> "LOG_LEVEL".equals(entry.get("key")))
                .findFirst()
                .orElseThrow();
        assertThat(plain.get("value")).isEqualTo("debug");
        assertThat(plain.get("masked")).isEqualTo(false);

        // The ciphertext must never be visible in the API response.
        assertThat(stored.toString()).doesNotContain("postgres://user:pass@db/app");
    }

    @Test
    void missingProjectReturnsAProblemResponse() {
        ResponseEntity<Map> response = restTemplate.getForEntity(
                "/api/v1/projects/does-not-exist", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).containsEntry("status", 404);
        assertThat(response.getBody()).containsKey("correlationId");
    }

    @Test
    void tunnelsReportThatTheyAreDisabled() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/v1/tunnels", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("enabled", false);
    }

    private static HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
