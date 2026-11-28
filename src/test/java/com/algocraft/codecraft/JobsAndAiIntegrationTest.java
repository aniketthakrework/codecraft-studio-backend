package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full job pipeline against PostgreSQL with the offline fake AI provider: HTTP → queued job →
 * worker claim → handler → prompt template → provider → validated result → usage record.
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "codecraft.workspace-path=target/test-workspace",
      "codecraft.jobs.poll-interval=200ms",
      "codecraft.ai.text-provider=fake"
    })
@AutoConfigureMockMvc
class JobsAndAiIntegrationTest {

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;

  @Test
  void healthCheckJobRunsToCompletionAndRecordsUsage() throws Exception {
    String body =
        mvc.perform(post("/api/v1/ai/health-check"))
            .andExpect(status().isAccepted())
            .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/api/v1/jobs/")))
            .andExpect(jsonPath("$.type").value("AI_HEALTH_CHECK"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID id = UUID.fromString(body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));

    JobResponse done = awaitTerminal(id);

    assertThat(done.status()).isEqualTo(JobStatus.SUCCEEDED);
    assertThat(done.attempts()).isEqualTo(1);
    assertThat(done.progress()).isEqualTo(100);
    assertThat(done.result())
        .containsEntry("status", "ok")
        .containsEntry("provider", "fake")
        .containsEntry("prompt", "ai.health-check@v1");

    mvc.perform(get("/api/v1/jobs/" + id)).andExpect(jsonPath("$.status").value("SUCCEEDED"));
    mvc.perform(post("/api/v1/jobs/" + id + "/cancel")).andExpect(status().isConflict());
    mvc.perform(post("/api/v1/jobs/" + id + "/retry")).andExpect(status().isConflict());

    mvc.perform(get("/api/v1/ai/usage"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.provider").value("fake"))
        .andExpect(jsonPath("$.budgetInr").value(2000))
        .andExpect(jsonPath("$.operations[?(@.operation == 'ai.health-check')].calls").exists());
  }

  @Test
  void sameIdempotencyKeyReturnsTheExistingJob() {
    String key = "test-" + UUID.randomUUID();
    JobResponse first = jobs.enqueue(JobType.AI_HEALTH_CHECK, null, Map.of(), key);
    JobResponse second = jobs.enqueue(JobType.AI_HEALTH_CHECK, null, Map.of(), key);
    assertThat(second.id()).isEqualTo(first.id());
  }

  @Test
  void listsJobsNewestFirst() throws Exception {
    jobs.enqueue(JobType.AI_HEALTH_CHECK, null, Map.of(), null);
    mvc.perform(get("/api/v1/jobs").param("size", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].type").value("AI_HEALTH_CHECK"));
  }

  private JobResponse awaitTerminal(UUID id) throws InterruptedException {
    Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
    JobResponse job = jobs.get(id);
    while (!job.status().isTerminal() && Instant.now().isBefore(deadline)) {
      Thread.sleep(100);
      job = jobs.get(id);
    }
    return job;
  }
}
