package io.hybrick.envvar;

import io.hybrick.project.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

/**
 * Data access for {@link EnvVariable}.
 */
@Repository
public interface EnvVarRepository extends JpaRepository<EnvVariable, UUID>,
        JpaSpecificationExecutor<EnvVariable> {

    boolean existsByProjectAndVarKey(Project project, String varKey);

    List<EnvVariable> findByProjectOrderByVarKey(Project project);

    @Modifying(clearAutomatically = true)
    @Query("delete from EnvVariable e where e.project = ?1")
    void deleteByProject(Project project);
}
