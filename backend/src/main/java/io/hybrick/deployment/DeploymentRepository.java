package io.hybrick.deployment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeploymentRepository extends JpaRepository<Deployment, String> {

    Optional<Deployment> findFirstByProjectIdAndStateOrderByCreatedAtDesc(String projectId,
                                                                        DeploymentState state);

    List<Deployment> findAllByProjectIdOrderByCreatedAtDesc(String projectId);

    List<Deployment> findAllByStateOrderByCreatedAtAsc(DeploymentState state);
}
