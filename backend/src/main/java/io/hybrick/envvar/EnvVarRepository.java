package io.hybrick.envvar;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnvVarRepository extends JpaRepository<EnvVar, String> {

    List<EnvVar> findAllByProjectIdOrderByKeyAsc(String projectId);

    Optional<EnvVar> findByProjectIdAndKey(String projectId, String key);

    void deleteAllByProjectId(String projectId);
}
