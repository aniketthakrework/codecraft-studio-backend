package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.Script;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScriptRepository extends JpaRepository<Script, UUID> {

  /** The current script is the newest version. */
  Optional<Script> findFirstByProjectIdOrderByVersionNumberDesc(UUID projectId);

  List<Script> findByProjectIdOrderByVersionNumberDesc(UUID projectId);

  Optional<Script> findByProjectIdAndVersionNumber(UUID projectId, int versionNumber);

  /** Lets a re-run job find the version it already saved. */
  Optional<Script> findFirstByGenerationJobId(UUID jobId);
}
