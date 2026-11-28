package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.repository.JobStore;
import java.util.Map;
import java.util.UUID;

/** What a running handler can see and do: its inputs, progress reporting and cancellation. */
public final class JobContext {

  private final JobSnapshot job;
  private final JobStore store;

  public JobContext(JobSnapshot job, JobStore store) {
    this.job = job;
    this.store = store;
  }

  public UUID jobId() {
    return job.id();
  }

  public UUID projectId() {
    return job.projectId();
  }

  /** 1-based attempt number. */
  public int attempt() {
    return job.attempt();
  }

  public Map<String, Object> payload() {
    return job.payload() == null ? Map.of() : job.payload();
  }

  public String requireString(String key) {
    Object value = payload().get(key);
    if (value == null || value.toString().isBlank()) {
      throw new NonRetryableException("Job payload is missing '" + key + "'");
    }
    return value.toString();
  }

  /** Visible to the UI while the job runs (0–100). */
  public void progress(int percent, String message) {
    store.updateProgress(job.id(), percent, message);
  }

  /** Long handlers should check this between steps and return early when it is true. */
  public boolean isCancelRequested() {
    return store.isCancelRequested(job.id());
  }
}
