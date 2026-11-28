package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Topic ideas end to end with the offline fake provider: generate (job) → stored ideas → repeated
 * generation is de-duplicated → select creates a project → deleting it releases the topic.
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
class TopicsIntegrationTest {

  private static final String HASHMAP = "How Java HashMap Works Internally";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;

  @Test
  void generateSelectAndReleaseTopics() throws Exception {
    JobResponse first = runGeneration();
    assertThat(first.status()).isEqualTo(JobStatus.SUCCEEDED);
    assertThat(first.result()).containsEntry("requested", 6).containsEntry("created", 6);

    // The fake provider returns the same ideas again: nothing new is stored.
    JobResponse second = runGeneration();
    assertThat(second.result()).containsEntry("created", 0).containsEntry("skippedDuplicates", 6);

    mvc.perform(get("/api/v1/topics").param("q", "hashmap works internally"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].source").value("AI"))
        .andExpect(jsonPath("$.content[0].keyPoints.length()").value(5));
    String topicId =
        extract(mvc.perform(get("/api/v1/topics").param("q", "hashmap works internally")).andReturn()
            .getResponse().getContentAsString(), "id");

    mvc.perform(get("/api/v1/topics").param("category", "SOFTWARE_ARCHITECTURE"))
        .andExpect(jsonPath("$.totalElements").value(2));

    String project =
        mvc.perform(post("/api/v1/topics/" + topicId + "/select"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.title").value(HASHMAP))
            .andExpect(jsonPath("$.topicId").value(topicId))
            .andExpect(jsonPath("$.audienceLevel").value("JUNIOR"))
            .andExpect(jsonPath("$.status").value("DRAFT"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String projectId = extract(project, "id");

    mvc.perform(get("/api/v1/topics/" + topicId)).andExpect(jsonPath("$.status").value("SELECTED"));
    mvc.perform(post("/api/v1/topics/" + topicId + "/select")).andExpect(status().isConflict());
    mvc.perform(post("/api/v1/topics/" + topicId + "/archive")).andExpect(status().isConflict());

    mvc.perform(delete("/api/v1/projects/" + projectId)).andExpect(status().isNoContent());
    mvc.perform(get("/api/v1/topics/" + topicId)).andExpect(jsonPath("$.status").value("IDEA"));
  }

  @Test
  void manualTopicsAreValidatedAndDeduplicated() throws Exception {
    String body =
        """
        {"title":"Clean Architecture Without the Ceremony","category":"SOFTWARE_CRAFTSMANSHIP",
         "difficultyLevel":"SENIOR","keyPoints":["Dependency rule","Ports and adapters"]}
        """;
    mvc.perform(post("/api/v1/topics").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.source").value("MANUAL"));
    mvc.perform(post("/api/v1/topics").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isConflict());

    mvc.perform(
            post("/api/v1/topics/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"count\":20}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.count").exists());
  }

  private JobResponse runGeneration() throws Exception {
    String body =
        mvc.perform(
                post("/api/v1/topics/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"count\":6,\"focus\":\"Java internals\"}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.type").value("TOPIC_GENERATION"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID id = UUID.fromString(extract(body, "id"));
    return await()
        .atMost(Duration.ofSeconds(20))
        .pollInterval(Duration.ofMillis(100))
        .until(() -> jobs.get(id), job -> job.status().isTerminal());
  }

  private static String extract(String json, String field) {
    Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
    if (!m.find()) {
      throw new AssertionError(field + " not found in " + json);
    }
    return m.group(1);
  }
}
