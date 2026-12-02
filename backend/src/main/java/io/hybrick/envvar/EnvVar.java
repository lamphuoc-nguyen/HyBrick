package io.hybrick.envvar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A single environment variable attached to a project.
 *
 * <p>When {@link #secret} is {@code true} the {@link #value} column holds the ciphertext produced
 * by {@link SecretCipher}; otherwise it holds the plaintext. This keeps non-secret values
 * readable for diagnostics while protecting credentials at rest.
 */
@Entity
@Table(name = "env_vars")
public class EnvVar {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Column(name = "var_key", nullable = false, length = 256)
    private String key;

    @Column(name = "var_value", nullable = false, length = 8192)
    private String value;

    @Column(name = "is_secret", nullable = false)
    private boolean secret;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EnvVar() {
    }

    public EnvVar(String projectId, String key, String value, boolean secret) {
        this.id = UUID.randomUUID().toString();
        this.projectId = projectId;
        this.key = key;
        this.value = value;
        this.secret = secret;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id;
    }

    public String getProjectId() {
        return projectId;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
        this.updatedAt = Instant.now();
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
        this.updatedAt = Instant.now();
    }

    public boolean isSecret() {
        return secret;
    }

    public void setSecret(boolean secret) {
        this.secret = secret;
        this.updatedAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
