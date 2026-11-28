package com.algocraft.codecraft.model;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A persistent unit of background work (AI generation, rendering, …). Claiming and progress
 * updates are done with plain SQL by {@code JobStore}; state transitions after execution live here.
 */
@Entity
@Table(name = "workflow_jobs")
public class WorkflowJob extends BaseEntity {

  private static final int MAX_ERROR_LENGTH = 4000;

  @Column(name = "project_id")
  private UUID projectId;

  @Enumerated(EnumType.STRING)
  @Column(name = "job_type", nullable = false, length = 50)
  private JobType jobType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private JobStatus status = JobStatus.QUEUED;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb")
  private Map<String, Object> payload;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb")
  private Map<String, Object> result;

  @Column(nullable = false)
  private int progress;

  @Column(name = "progress_message", length = 500)
  private String progressMessage;

  @Column(nullable = false)
  private int attempts;

  @Column(name = "max_attempts", nullable = false)
  private int maxAttempts;

  @Column(name = "idempotency_key", length = 200)
  private String idempotencyKey;

  @Column(name = "error_message", columnDefinition = "text")
  private String errorMessage;

  @Column(name = "cancel_requested", nullable = false)
  private boolean cancelRequested;

  @Column(name = "run_after", nullable = false)
  private Instant runAfter;

  // locked_by, locked_at, started_at and the attempts increment are written by JobStore.claim (SQL);
  // the entity only clears the lock when a job finishes.
  @Column(name = "locked_by", length = 100)
  private String lockedBy;

  @Column(name = "locked_at")
  private Instant lockedAt;

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  protected WorkflowJob() {}

  public WorkflowJob(
      JobType jobType,
      UUID projectId,
      Map<String, Object> payload,
      String idempotencyKey,
      int maxAttempts) {
    this.jobType = jobType;
    this.projectId = projectId;
    this.payload = payload;
    this.idempotencyKey = idempotencyKey;
    this.maxAttempts = maxAttempts;
    this.runAfter = Instant.now();
  }

  public void succeed(Map<String, Object> result, Instant now) {
    if (cancelRequested) {
      cancel(now);
      return;
    }
    this.status = JobStatus.SUCCEEDED;
    this.result = result;
    this.progress = 100;
    this.errorMessage = null;
    this.completedAt = now;
    unlock();
  }

  /**
   * Records a failed attempt. Retryable failures go back to the queue with exponential backoff
   * until {@code maxAttempts} is reached; everything else fails permanently.
   */
  public void fail(String error, boolean retryable, Duration baseBackoff, Instant now) {
    this.errorMessage = truncate(error);
    unlock();
    if (cancelRequested) {
      cancel(now);
    } else if (retryable && attempts < maxAttempts) {
      this.status = JobStatus.QUEUED;
      this.runAfter = now.plus(baseBackoff.multipliedBy(1L << Math.max(0, attempts - 1)));
    } else {
      this.status = JobStatus.FAILED;
      this.completedAt = now;
    }
  }

  /** Queued jobs are cancelled at once; running jobs are flagged and stop when the handler returns. */
  public void requestCancel(Instant now) {
    switch (status) {
      case QUEUED -> cancel(now);
      case RUNNING -> this.cancelRequested = true;
      default -> throw new ConflictException("Job is already " + status);
    }
  }

  /** Puts a FAILED or CANCELLED job back in the queue with a fresh set of attempts. */
  public void retry(Instant now) {
    if (status != JobStatus.FAILED && status != JobStatus.CANCELLED) {
      throw new ConflictException("Only FAILED or CANCELLED jobs can be retried (status: " + status + ")");
    }
    this.status = JobStatus.QUEUED;
    this.attempts = 0;
    this.cancelRequested = false;
    this.errorMessage = null;
    this.progress = 0;
    this.progressMessage = null;
    this.completedAt = null;
    this.runAfter = now;
  }

  private void cancel(Instant now) {
    this.status = JobStatus.CANCELLED;
    this.completedAt = now;
    unlock();
  }

  private void unlock() {
    this.lockedBy = null;
    this.lockedAt = null;
  }

  private static String truncate(String s) {
    if (s == null) {
      return null;
    }
    return s.length() <= MAX_ERROR_LENGTH ? s : s.substring(0, MAX_ERROR_LENGTH);
  }

  public UUID getProjectId() {
    return projectId;
  }

  public JobType getJobType() {
    return jobType;
  }

  public JobStatus getStatus() {
    return status;
  }

  public Map<String, Object> getPayload() {
    return payload;
  }

  public Map<String, Object> getResult() {
    return result;
  }

  public int getProgress() {
    return progress;
  }

  public String getProgressMessage() {
    return progressMessage;
  }

  public int getAttempts() {
    return attempts;
  }

  public int getMaxAttempts() {
    return maxAttempts;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public boolean isCancelRequested() {
    return cancelRequested;
  }

  public Instant getRunAfter() {
    return runAfter;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }
}
