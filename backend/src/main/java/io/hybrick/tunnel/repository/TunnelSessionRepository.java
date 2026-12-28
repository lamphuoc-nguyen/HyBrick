package io.hybrick.tunnel.repository;

import io.hybrick.project.entity.Project;
import io.hybrick.tunnel.entity.TunnelSession;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link TunnelSession}.
 */
@Repository
public interface TunnelSessionRepository extends JpaRepository<TunnelSession, UUID>,
        JpaSpecificationExecutor<TunnelSession> {

    List<TunnelSession> findByProjectOrderByCreatedAtDesc(Project project);

    List<TunnelSession> findByStatusInOrderByCreatedAtDesc(List<String> statuses);

    long countByStatus(String status);

    @Query("UPDATE TunnelSession t SET t.status = 'EXPIRED' WHERE t.status = 'CONNECTED' "
            + "AND t.expiresAt < :now")
    int markExpired(@Param("now") Instant now);

    boolean existsByProjectAndStatusIn(Project project, List<String> statuses);
}
