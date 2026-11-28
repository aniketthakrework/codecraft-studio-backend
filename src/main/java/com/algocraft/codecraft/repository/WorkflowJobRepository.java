package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.WorkflowJob;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface WorkflowJobRepository
    extends JpaRepository<WorkflowJob, UUID>, JpaSpecificationExecutor<WorkflowJob> {

  Optional<WorkflowJob> findByIdempotencyKey(String idempotencyKey);
}
