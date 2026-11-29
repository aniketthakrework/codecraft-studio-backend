package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Grounded research end to end, offline: fake AI plan → allow-list (1 blocked) → fake page
 * downloads (1 broken) → fake brief citing S1..S4 → facts → review → re-run keeps reviewed facts.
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
class ResearchIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;

  @Test
  void researchReviewAndRerun() throws Exception {
    String projectId = createProject();
    String base = "/api/v1/projects/" + projectId + "/research";

    JobResponse first = run(base);
    assertThat(first.status()).isEqualTo(JobStatus.SUCCEEDED);
    assertThat(first.result())
        .containsEntry("sourcesRead", 4)
        .containsEntry("sourcesBroken", 1)
        .containsEntry("facts", 14)
        .containsEntry("sourcedFacts", 13)
        .containsEntry("aiExplanations", 1);

    String research = getJson(base);
    assertThat((String) JsonPath.read(research, "$.projectStatus")).isEqualTo("RESEARCH_READY");
    assertThat((List<?>) JsonPath.read(research, "$.outline")).hasSize(11);
    assertThat((List<String>) JsonPath.read(research, "$.sources[*].linkStatus"))
        .containsExactlyInAnyOrder("OK", "OK", "OK", "BROKEN", "OK", "BLOCKED");
    assertThat((Integer) JsonPath.read(research, "$.counts.pending")).isEqualTo(14);
    assertThat((String) JsonPath.read(research, "$.facts[13].kind")).isEqualTo("AI_EXPLANATION");

    String firstFact = JsonPath.read(research, "$.facts[0].id");
    String secondFact = JsonPath.read(research, "$.facts[1].id");
    String firstFactSource = JsonPath.read(research, "$.facts[0].sourceId");
    review(base, firstFact, "VERIFIED");
    review(base, secondFact, "REJECTED");

    // A source backing a reviewed fact cannot be removed.
    mvc.perform(delete(base + "/sources/" + firstFactSource)).andExpect(status().isConflict());

    mvc.perform(
            post(base + "/sources")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"ftp://example.com/file\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post(base + "/sources")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://example.org/my-notes\",\"title\":\"My notes\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.origin").value("MANUAL"))
        .andExpect(jsonPath("$.linkStatus").value("UNCHECKED"));

    JobResponse second = run(base);
    assertThat(second.result()).containsEntry("keptReviewedFacts", 2).containsEntry("facts", 14);

    String rerun = getJson(base);
    assertThat((Integer) JsonPath.read(rerun, "$.counts.verified")).isEqualTo(1);
    assertThat((Integer) JsonPath.read(rerun, "$.counts.rejected")).isEqualTo(1);
    assertThat((Integer) JsonPath.read(rerun, "$.counts.pending")).isEqualTo(14);
    assertThat((String) JsonPath.read(rerun, "$.facts[0].id")).isEqualTo(firstFact);
    // The manual page was tried and (offline) reported broken rather than failing the run.
    assertThat((List<String>) JsonPath.read(rerun, "$.sources[?(@.origin == 'MANUAL')].linkStatus"))
        .containsExactly("BROKEN");
  }

  @Test
  void unknownProjectIs404() throws Exception {
    mvc.perform(get("/api/v1/projects/" + UUID.randomUUID() + "/research"))
        .andExpect(status().isNotFound());
  }

  private String createProject() throws Exception {
    String body =
        mvc.perform(
                post("/api/v1/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"channelId\":\"%s\",\"title\":\"How Java HashMap Works Internally\"}"
                            .formatted(CHANNEL)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.id");
  }

  private JobResponse run(String base) throws Exception {
    String body =
        mvc.perform(post(base))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.type").value("RESEARCH_GENERATION"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
    return await()
        .atMost(Duration.ofSeconds(20))
        .pollInterval(Duration.ofMillis(100))
        .until(() -> jobs.get(id), job -> job.status().isTerminal());
  }

  private void review(String base, String factId, String status) throws Exception {
    mvc.perform(
            patch(base + "/facts/" + factId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"%s\"}".formatted(status)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.verificationStatus").value(status));
  }

  private String getJson(String url) throws Exception {
    return mvc.perform(get(url))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }
}
