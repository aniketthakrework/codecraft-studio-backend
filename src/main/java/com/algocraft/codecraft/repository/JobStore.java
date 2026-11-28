package com.algocraft.codecraft.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Low-level job queue operations that need SQL features JPA does not expose: atomic claiming with
 * {@code FOR UPDATE SKIP LOCKED} and cheap progress writes from inside running handlers.
 */
@Repository
public class JobStore {

  private final JdbcClient jdbc;

  public JobStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Atomically moves up to {@code limit} due QUEUED jobs to RUNNING and returns their ids. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public List<UUID> claim(int limit, String workerId) {
    return jdbc.sql(
            """
            UPDATE workflow_jobs
               SET status = 'RUNNING',
                   attempts = attempts + 1,
                   locked_by = :worker,
                   locked_at = now(),
                   started_at = COALESCE(started_at, now()),
                   updated_at = now(),
                   version = version + 1
             WHERE id IN (SELECT id
                            FROM workflow_jobs
                           WHERE status = 'QUEUED' AND run_after <= now()
                           ORDER BY run_after, created_at
                           LIMIT :limit
                             FOR UPDATE SKIP LOCKED)
            RETURNING id
            """)
        .param("worker", workerId)
        .param("limit", limit)
        .query(UUID.class)
        .list();
  }

  /**
   * Progress is informational and written outside optimistic locking so a handler reporting
   * progress never conflicts with a user cancelling the job.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void updateProgress(UUID jobId, int percent, String message) {
    jdbc.sql(
            """
            UPDATE workflow_jobs
               SET progress = :progress, progress_message = :message, updated_at = now()
             WHERE id = :id AND status = 'RUNNING'
            """)
        .param("progress", Math.clamp(percent, 0, 100))
        .param("message", message == null ? null : message.substring(0, Math.min(500, message.length())))
        .param("id", jobId)
        .update();
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
  public boolean isCancelRequested(UUID jobId) {
    return jdbc.sql("SELECT cancel_requested FROM workflow_jobs WHERE id = :id")
        .param("id", jobId)
        .query(Boolean.class)
        .optional()
        .orElse(false);
  }

  /**
   * Returns jobs left RUNNING by a previous process (crash, restart) to the queue. Safe because a
   * single local instance runs the worker.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public int requeueOrphaned() {
    return jdbc.sql(
            """
            UPDATE workflow_jobs
               SET status = 'QUEUED', locked_by = NULL, locked_at = NULL,
                   run_after = now(), updated_at = now(), version = version + 1
             WHERE status = 'RUNNING'
            """)
        .update();
  }
}
