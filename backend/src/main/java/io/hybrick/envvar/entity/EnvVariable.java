package io.hybrick.envvar.entity;

import io.hybrick.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A single environment variable bound to a project.
 *
 * <p>The value is stored already encrypted ({@code var_value_enc}) at the application layer; the
 * database never sees plaintext secrets.
 */
@Entity
@Table(name = "env_variables")
public class EnvVariable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "var_key", nullable = false, length = 255)
    private String varKey;

    @Column(name = "var_value_enc", nullable = false)
    private String varValueEnc;

    @Column(name = "is_secret", nullable = false)
    private boolean secret;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected EnvVariable() {
    }

    public EnvVariable(Project project, String varKey, String varValueEnc, boolean secret) {
        this.project = project;
        this.varKey = varKey;
        this.varValueEnc = varValueEnc;
        this.secret = secret;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Project getProject() {
        return project;
    }

    public void setProject(Project project) {
        this.project = project;
    }

    public String getVarKey() {
        return varKey;
    }

    public void setVarKey(String varKey) {
        this.varKey = varKey;
    }

    public String getVarValueEnc() {
        return varValueEnc;
    }

    public void setVarValueEnc(String varValueEnc) {
        this.varValueEnc = varValueEnc;
    }

    public boolean isSecret() {
        return secret;
    }

    public void setSecret(boolean secret) {
        this.secret = secret;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EnvVariable that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
