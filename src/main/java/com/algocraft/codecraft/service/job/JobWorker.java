package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.config.JobProperties;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.repository.JobStore;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls the job table and runs due jobs on a small, bounded thread pool so long AI and rendering
 * work never blocks HTTP requests or saturates the laptop.
 */
@Component
@ConditionalOnProperty(
    prefix = "codecraft.jobs",
    name = "worker-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class JobWorker implements DisposableBean {

  private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

  private final WorkflowJobService jobs;
  private final JobStore store;
  private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);
  private final Semaphore slots;
  private final ExecutorService executor;
  private final String workerId;
  private volatile boolean ready;

  public JobWorker(
      WorkflowJobService jobs, JobStore store, List<JobHandler> handlerBeans, JobProperties props) {
    this.jobs = jobs;
    this.store = store;
    for (JobHandler h : handlerBeans) {
      if (handlers.putIfAbsent(h.type(), h) != null) {
        throw new IllegalStateException("Two handlers registered for job type " + h.type());
      }
    }
    var missing = EnumSet.allOf(JobType.class);
    missing.removeAll(handlers.keySet());
    if (!missing.isEmpty()) {
      log.warn("No handler for job types {}; such jobs will fail", missing);
    }
    this.slots = new Semaphore(props.concurrency());
    this.executor =
        Executors.newFixedThreadPool(
            props.concurrency(), Thread.ofPlatform().name("codecraft-job-", 1).factory());
    this.workerId = "local-" + ProcessHandle.current().pid();
  }

  /** Re-queue jobs a previous process left RUNNING, then start polling. */
  @EventListener(ApplicationReadyEvent.class)
  public void start() {
    int recovered = store.requeueOrphaned();
    if (recovered > 0) {
      log.info("Re-queued {} job(s) interrupted by a previous shutdown", recovered);
    }
    ready = true;
    log.info("Job worker {} started with {} slot(s)", workerId, slots.availablePermits());
  }

  @Scheduled(fixedDelayString = "${codecraft.jobs.poll-interval:2s}")
  public void poll() {
    if (!ready) {
      return;
    }
    int free = slots.availablePermits();
    if (free == 0) {
      return;
    }
    List<UUID> claimed;
    try {
      claimed = store.claim(free, workerId);
    } catch (RuntimeException e) {
      log.warn("Could not poll job queue: {}", e.getMessage());
      return;
    }
    for (UUID id : claimed) {
      slots.acquireUninterruptibly(); // never blocks: we claimed at most `free` jobs
      executor.execute(
          () -> {
            try {
              run(id);
            } finally {
              slots.release();
            }
          });
    }
  }

  void run(UUID id) {
    JobSnapshot job;
    try {
      job = jobs.snapshot(id);
    } catch (RuntimeException e) {
      log.error("Cannot load claimed job {}", id, e);
      return;
    }
    long started = System.nanoTime();
    try {
      JobHandler handler = handlers.get(job.type());
      if (handler == null) {
        throw new NonRetryableException("No handler registered for job type " + job.type());
      }
      log.info("Running job {} {} (attempt {}/{})", job.type(), id, job.attempt(), job.maxAttempts());
      Map<String, Object> result = handler.handle(new JobContext(job, store));
      retryOnConflict(() -> {
        jobs.complete(id, result);
        return null;
      });
      log.info("Job {} {} finished in {} ms", job.type(), id, elapsedMs(started));
    } catch (Exception e) {
      boolean retryable = !(e instanceof NonRetryableException);
      String message = describe(e);
      JobStatus next = retryOnConflict(() -> jobs.fail(id, message, retryable));
      if (next == JobStatus.QUEUED) {
        log.warn("Job {} {} failed, will retry: {}", job.type(), id, message);
      } else {
        log.error("Job {} {} failed permanently: {}", job.type(), id, message, e);
      }
    }
  }

  /** A user may cancel while the job finishes; reload and apply the transition again. */
  private static <T> T retryOnConflict(Supplier<T> action) {
    for (int attempt = 1; ; attempt++) {
      try {
        return action.get();
      } catch (OptimisticLockingFailureException e) {
        if (attempt == 3) {
          throw e;
        }
      }
    }
  }

  private static String describe(Throwable e) {
    String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    Throwable cause = e.getCause();
    if (cause != null && cause.getMessage() != null && !message.contains(cause.getMessage())) {
      message += " (caused by: " + cause.getMessage() + ")";
    }
    return message;
  }

  private static long elapsedMs(long startNanos) {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
  }

  @Override
  public void destroy() throws InterruptedException {
    ready = false;
    executor.shutdown();
    if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
      log.warn("Jobs still running at shutdown; they will be re-queued on next start");
      executor.shutdownNow();
    }
  }
}
