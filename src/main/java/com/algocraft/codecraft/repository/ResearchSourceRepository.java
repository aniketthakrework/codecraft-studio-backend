package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.ResearchSource;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResearchSourceRepository extends JpaRepository<ResearchSource, UUID> {

  List<ResearchSource> findByProjectIdOrderByCreatedAtAsc(UUID projectId);

  Optional<ResearchSource> findByProjectIdAndUrl(UUID projectId, String url);

  Optional<ResearchSource> findByIdAndProjectId(UUID id, UUID projectId);
}
