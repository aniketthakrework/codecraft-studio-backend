package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.Scene;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SceneRepository extends JpaRepository<Scene, UUID> {

  List<Scene> findByProjectIdOrderBySequenceNumberAsc(UUID projectId);

  Optional<Scene> findByIdAndProjectId(UUID id, UUID projectId);

  boolean existsByGenerationJobId(UUID jobId);

  /** A new scene plan replaces the previous one. */
  @Modifying(flushAutomatically = true)
  @Query("delete from Scene s where s.projectId = :projectId")
  int deleteByProject(UUID projectId);
}
