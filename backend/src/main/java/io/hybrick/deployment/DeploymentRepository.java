package io.hybrick.deployment;

import io.hybrick.project.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

/**
 * Data access for {@link Deployment}.
 */
@Repository
public interface DeploymentRepository extends JpaRepository<Deployment, UUID>,
        JpaSpecificationExecutor<Deployment> {

    List<Deployment> findByProjectOrderByCreatedAtDesc(Project project);

    boolean existsByProjectAndStatusIsNot(Project project, String status);
}
