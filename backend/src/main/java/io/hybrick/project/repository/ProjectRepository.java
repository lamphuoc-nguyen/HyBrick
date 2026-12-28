package io.hybrick.project.repository;

import io.hybrick.project.entity.Project;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link Project}.
 *
 * <p>Provides the standard CRUD operations plus a slug lookup used to reject duplicate slugs and to
 * resolve a project by its public route key.
 */
@Repository
public interface ProjectRepository extends JpaRepository<Project, UUID> {

    boolean existsBySlug(String slug);

    Project findBySlug(String slug);
}
