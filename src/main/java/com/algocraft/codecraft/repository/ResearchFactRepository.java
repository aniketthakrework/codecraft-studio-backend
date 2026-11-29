package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.ResearchFact;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ResearchFactRepository extends JpaRepository<ResearchFact, UUID> {

  List<ResearchFact> findByProjectIdOrderBySortOrderAsc(UUID projectId);

  Optional<ResearchFact> findByIdAndProjectId(UUID id, UUID projectId);

  boolean existsBySourceIdAndVerificationStatusNot(UUID sourceId, VerificationStatus status);

  /** Unreviewed facts are replaced on every research run; reviewed ones are kept. */
  @Modifying(flushAutomatically = true)
  @Query(
      "delete from ResearchFact f where f.projectId = :projectId and f.verificationStatus = 'PENDING'")
  int deletePending(UUID projectId);
}
