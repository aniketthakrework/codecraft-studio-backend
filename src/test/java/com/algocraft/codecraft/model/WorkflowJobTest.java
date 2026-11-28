package com.algocraft.codecraft.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class WorkflowJobTest {

  private static final Duration BACKOFF = Duration.ofSeconds(30);
  private static final Instant NOW = Instant.parse("2026-11-28T12:00:00Z");
  private static final int MAX_ATTEMPTS = 3;

  @Test
  void retryableFailureRequeuesWithExponentialBackoff() {
    WorkflowJob job = running(1);
    job.fail("rate limited", true, BACKOFF, NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.QUEUED);
    assertThat(job.getRunAfter()).isEqualTo(NOW.plusSeconds(30));

    ReflectionTestUtils.setField(job, "status", JobStatus.RUNNING);
    ReflectionTestUtils.setField(job, "attempts", 2);
    job.fail("rate limited", true, BACKOFF, NOW);
    assertThat(job.getRunAfter()).isEqualTo(NOW.plusSeconds(60));
  }

  @Test
  void failsPermanentlyWhenAttemptsAreExhausted() {
    WorkflowJob job = running(3);
    job.fail("still down", true, BACKOFF, NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
    assertThat(job.getCompletedAt()).isEqualTo(NOW);
    assertThat(job.getErrorMessage()).isEqualTo("still down");
  }

  @Test
  void nonRetryableFailureFailsImmediately() {
    WorkflowJob job = running(1);
    job.fail("bad key", false, BACKOFF, NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
  }

  @Test
  void succeedStoresResult() {
    WorkflowJob job = running(1);
    job.succeed(Map.of("ok", true), NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.SUCCEEDED);
    assertThat(job.getProgress()).isEqualTo(100);
    assertThat(job.getResult()).containsEntry("ok", true);
  }

  @Test
  void cancellingQueuedJobIsImmediate() {
    WorkflowJob job = new WorkflowJob(JobType.AI_HEALTH_CHECK, null, Map.of(), null, MAX_ATTEMPTS);
    job.requestCancel(NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.CANCELLED);
  }

  @Test
  void cancellingRunningJobTakesEffectWhenItFinishes() {
    WorkflowJob job = running(1);
    job.requestCancel(NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.RUNNING);
    assertThat(job.isCancelRequested()).isTrue();

    job.succeed(Map.of("ignored", true), NOW);
    assertThat(job.getStatus()).isEqualTo(JobStatus.CANCELLED);
    assertThat(job.getResult()).isNull();
  }

  @Test
  void cannotCancelFinishedJob() {
    WorkflowJob job = running(1);
    job.succeed(Map.of(), NOW);
    assertThatThrownBy(() -> job.requestCancel(NOW)).isInstanceOf(ConflictException.class);
  }

  @Test
  void retryResetsFailedJob() {
    WorkflowJob job = running(3);
    job.fail("down", true, BACKOFF, NOW);

    job.retry(NOW);

    assertThat(job.getStatus()).isEqualTo(JobStatus.QUEUED);
    assertThat(job.getAttempts()).isZero();
    assertThat(job.getErrorMessage()).isNull();
  }

  @Test
  void cannotRetrySucceededJob() {
    WorkflowJob job = running(1);
    job.succeed(Map.of(), NOW);
    assertThatThrownBy(() -> job.retry(NOW)).isInstanceOf(ConflictException.class);
  }

  /** Simulates the state JobStore.claim leaves a job in. */
  private static WorkflowJob running(int attempts) {
    WorkflowJob job = new WorkflowJob(JobType.AI_HEALTH_CHECK, null, Map.of(), null, MAX_ATTEMPTS);
    ReflectionTestUtils.setField(job, "status", JobStatus.RUNNING);
    ReflectionTestUtils.setField(job, "attempts", attempts);
    return job;
  }
}
