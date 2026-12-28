package io.hybrick.deployment.repository;

import io.hybrick.deployment.entity.Deployment;
import io.hybrick.project.entity.Project;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Deployment}.
 */
@Repository
public interface DeploymentRepository extends JpaRepository<Deployment, UUID>,
        JpaSpecificationExecutor<Deployment> {

    List<Deployment> findByProjectOrderByCreatedAtDesc(Project project);

    boolean existsByProjectAndStatusIsNot(Project project, String status);

    Optional<Deployment> findFirstByProjectIdAndStatusOrderByCreatedAtDesc(
            @Param("projectId") UUID projectId, @Param("status") String status);

    /**
     * Claims the oldest QUEUED deployment for processing with a pessimistic write lock, so only
     * one worker instance can pick it up at a time.
     *
     * @return the deployment to process, or empty if none is queued
     */
    @Query("SELECT d FROM Deployment d WHERE d.status = 'QUEUED' ORDER BY d.createdAt ASC")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Deployment> findOneQueuedForProcessing();
}
