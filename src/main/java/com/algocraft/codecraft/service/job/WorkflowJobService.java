package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.config.JobProperties;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.PageResponse;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates jobs and applies their state transitions. Execution is done by {@link JobWorker}. */
@Service
@Transactional(readOnly = true)
public class WorkflowJobService {

  private final WorkflowJobRepository jobs;
  private final JobProperties properties;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public WorkflowJobService(
      WorkflowJobRepository jobs,
      JobProperties properties,
      Clock clock,
      ApplicationEventPublisher events) {
    this.jobs = jobs;
    this.properties = properties;
    this.clock = clock;
    this.events = events;
  }

  /**
   * Queues a job. With an idempotency key, a repeated request returns the existing job instead of
   * creating a duplicate (e.g. a double-clicked "Generate" button).
   */
  @Transactional
  public JobResponse enqueue(
      JobType type, UUID projectId, Map<String, Object> payload, String idempotencyKey) {
    if (idempotencyKey != null) {
      var existing = jobs.findByIdempotencyKey(idempotencyKey);
      if (existing.isPresent()) {
        return JobResponse.from(existing.get());
      }
    }
    WorkflowJob job =
        new WorkflowJob(type, projectId, payload, idempotencyKey, properties.defaultMaxAttempts());
    return JobResponse.from(jobs.saveAndFlush(job));
  }

  public JobResponse get(UUID id) {
    return JobResponse.from(require(id));
  }

  public PageResponse<JobResponse> list(UUID projectId, JobStatus status, Pageable pageable) {
    Specification<WorkflowJob> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (projectId != null) {
            predicates.add(cb.equal(root.get("projectId"), projectId));
          }
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };
    return PageResponse.of(jobs.findAll(spec, pageable), JobResponse::from);
  }

  @Transactional
  public JobResponse cancel(UUID id) {
    WorkflowJob job = require(id);
    job.requestCancel(clock.instant());
    WorkflowJob saved = jobs.saveAndFlush(job);
    publishIfFinished(saved); // a queued job is cancelled immediately
    return JobResponse.from(saved);
  }

  @Transactional
  public JobResponse retry(UUID id) {
    WorkflowJob job = require(id);
    job.retry(clock.instant());
    return JobResponse.from(jobs.saveAndFlush(job));
  }

  // ---- used by JobWorker; each call is its own transaction ----

  public JobSnapshot snapshot(UUID id) {
    WorkflowJob j = require(id);
    return new JobSnapshot(
        j.getId(), j.getJobType(), j.getProjectId(), j.getPayload(), j.getAttempts(), j.getMaxAttempts());
  }

  @Transactional
  public void complete(UUID id, Map<String, Object> result) {
    WorkflowJob job = require(id);
    job.succeed(result, clock.instant());
    publishIfFinished(jobs.saveAndFlush(job));
  }

  @Transactional
  public JobStatus fail(UUID id, String error, boolean retryable) {
    WorkflowJob job = require(id);
    job.fail(error, retryable, properties.retryBackoff(), clock.instant());
    publishIfFinished(jobs.saveAndFlush(job));
    return job.getStatus();
  }

  private void publishIfFinished(WorkflowJob job) {
    if (job.getStatus().isTerminal()) {
      events.publishEvent(
          new JobFinishedEvent(job.getId(), job.getJobType(), job.getProjectId(), job.getStatus()));
    }
  }

  private WorkflowJob require(UUID id) {
    return jobs.findById(id).orElseThrow(() -> new ResourceNotFoundException("Job", id));
  }
}
