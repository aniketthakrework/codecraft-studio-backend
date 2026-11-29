package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.ExportPackage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExportPackageRepository extends JpaRepository<ExportPackage, UUID> {

  Optional<ExportPackage> findFirstByProjectIdOrderByCreatedAtDesc(UUID projectId);

  List<ExportPackage> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

  boolean existsByGenerationJobId(UUID jobId);
}
