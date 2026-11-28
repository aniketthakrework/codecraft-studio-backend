package com.algocraft.codecraft.service.job;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.config.JobProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.repository.JobStore;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

class JobWorkerTest {

  private final WorkflowJobService jobs = mock(WorkflowJobService.class);
  private final JobStore store = mock(JobStore.class);
  private final JobHandler handler = mock(JobHandler.class);
  private final UUID id = UUID.randomUUID();
  private JobWorker worker;

  @BeforeEach
  void setUp() {
    when(handler.type()).thenReturn(JobType.AI_HEALTH_CHECK);
    worker =
        new JobWorker(
            jobs,
            store,
            List.of(handler),
            new JobProperties(true, 1, Duration.ofSeconds(1), 3, Duration.ofSeconds(1)));
    when(jobs.snapshot(id))
        .thenReturn(new JobSnapshot(id, JobType.AI_HEALTH_CHECK, null, Map.of(), 1, 3));
    when(jobs.fail(any(), any(), anyBoolean())).thenReturn(JobStatus.QUEUED);
  }

  @AfterEach
  void tearDown() throws InterruptedException {
    worker.destroy();
  }

  @Test
  void completesJobWithHandlerResult() throws Exception {
    when(handler.handle(any())).thenReturn(Map.of("ok", true));

    worker.run(id);

    verify(jobs).complete(id, Map.of("ok", true));
    verify(jobs, never()).fail(any(), any(), anyBoolean());
  }

  @Test
  void transientFailureIsRetryable() throws Exception {
    when(handler.handle(any())).thenThrow(new AiProviderException("HTTP 503"));

    worker.run(id);

    verify(jobs).fail(eq(id), contains("HTTP 503"), eq(true));
  }

  @Test
  void permanentFailureIsNotRetried() throws Exception {
    when(handler.handle(any())).thenThrow(new AiConfigurationException("bad key"));

    worker.run(id);

    verify(jobs).fail(eq(id), contains("bad key"), eq(false));
  }

  @Test
  void retriesCompletionAfterConcurrentCancel() throws Exception {
    when(handler.handle(any())).thenReturn(Map.of());
    org.mockito.Mockito.doThrow(new OptimisticLockingFailureException("conflict"))
        .doNothing()
        .when(jobs)
        .complete(id, Map.of());

    worker.run(id);

    verify(jobs, org.mockito.Mockito.times(2)).complete(id, Map.of());
  }
}
