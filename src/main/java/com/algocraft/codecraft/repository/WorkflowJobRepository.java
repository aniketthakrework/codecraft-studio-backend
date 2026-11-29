package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface WorkflowJobRepository
    extends JpaRepository<WorkflowJob, UUID>, JpaSpecificationExecutor<WorkflowJob> {

  Optional<WorkflowJob> findByIdempotencyKey(String idempotencyKey);

  /** The newest unfinished job of a type for a project, so a reloaded page can resume progress. */
  Optional<WorkflowJob> findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
      UUID projectId, JobType jobType, Collection<JobStatus> statuses);
}
