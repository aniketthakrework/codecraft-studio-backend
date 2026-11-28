package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.model.enums.JobType;
import java.util.Map;

/**
 * Executes one {@link JobType}. Handlers run on a worker thread outside any request, may take
 * minutes, and should be safe to run again: a job can be retried after a transient failure or a
 * restart. Throw {@code NonRetryableException} for permanent failures; anything else is retried.
 */
public interface JobHandler {

  JobType type();

  /** Returns a small JSON-serialisable result stored on the job (ids, counts, metadata). */
  Map<String, Object> handle(JobContext context) throws Exception;
}
