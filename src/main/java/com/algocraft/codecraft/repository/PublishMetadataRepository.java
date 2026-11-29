package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.PublishMetadata;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublishMetadataRepository extends JpaRepository<PublishMetadata, UUID> {

  Optional<PublishMetadata> findByProjectId(UUID projectId);
}
