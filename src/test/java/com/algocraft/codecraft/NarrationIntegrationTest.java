package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

/**
 * Narration end to end with the offline voice: scenes → narrate all → stream audio → edit one
 * scene (stale) → narrate only that one → change the voice (all stale) → re-plan scenes (files
 * removed).
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "codecraft.workspace-path=target/test-workspace",
      "codecraft.jobs.poll-interval=200ms",
      "codecraft.ai.text-provider=fake",
      "codecraft.voice.provider=fake"
    })
@AutoConfigureMockMvc
class NarrationIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;
  @Autowired JsonMapper json;
  @Autowired AssetRepository assets;
  @Autowired WorkspaceStorage storage;

  @Test
  void narrateStreamEditRegenerate() throws Exception {
    String projectId = createProject();
    String api = "/api/v1/projects/" + projectId;

    mvc.perform(get(api + "/voice"))
        .andExpect(jsonPath("$.blockedReason").value(containsString("Plan the scenes")))
        .andExpect(jsonPath("$.provider").value("fake"))
        .andExpect(jsonPath("$.providerFree").value(true));
    mvc.perform(post(api + "/voice/generate")).andExpect(status().isConflict());

    planScenes(api);

    // 1. Narrate every scene.
    JobResponse first = succeed(accepted(post(api + "/voice/generate")));
    assertThat(first.result()).containsEntry("generated", 16).containsEntry("skipped", 0);

    String voice = getJson(api + "/voice");
    assertThat((Integer) JsonPath.read(voice, "$.counts.ready")).isEqualTo(16);
    assertThat(((Number) JsonPath.read(voice, "$.totalDurationMs")).longValue())
        .isBetween(480_000L, 600_000L);
    String url = JsonPath.read(voice, "$.scenes[0].audio.url");
    String firstAsset = JsonPath.read(voice, "$.scenes[0].audio.assetId");

    // 2. Stream it, including a range request for seeking.
    byte[] wav =
        mvc.perform(get(url))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "audio/wav"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(new String(wav, 0, 4)).isEqualTo("RIFF");
    mvc.perform(get(url).header("Range", "bytes=0-99"))
        .andExpect(status().isPartialContent())
        .andExpect(header().string("Content-Length", "100"));

    // Everything is up to date: nothing to do.
    mvc.perform(post(api + "/voice/generate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(containsString("up-to-date")));

    // 3. Editing a scene's narration makes only that scene stale.
    Map<String, Object> scene = JsonPath.read(getJson(api + "/scenes"), "$.scenes[0]");
    mvc.perform(
            put(api + "/scenes/" + scene.get("id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "version", scene.get("version"),
                            "title", scene.get("title"),
                            "narration", "You call put, and it returns at once.",
                            "visualType", scene.get("visualType"),
                            "visualPrompt", scene.get("visualPrompt"),
                            "requiredAssets", List.of()))))
        .andExpect(status().isOk());
    assertThat((Integer) JsonPath.read(getJson(api + "/voice"), "$.counts.stale")).isEqualTo(1);
    String oldPath = assets.findById(UUID.fromString(firstAsset)).orElseThrow().getStoragePath();

    JobResponse onlyStale = succeed(accepted(post(api + "/voice/generate")));
    assertThat(onlyStale.result()).containsEntry("generated", 1);
    String afterEdit = getJson(api + "/voice");
    assertThat((Integer) JsonPath.read(afterEdit, "$.counts.ready")).isEqualTo(16);
    // Same asset row, new file; the old file is gone.
    assertThat((String) JsonPath.read(afterEdit, "$.scenes[0].audio.assetId")).isEqualTo(firstAsset);
    String newPath = assets.findById(UUID.fromString(firstAsset)).orElseThrow().getStoragePath();
    assertThat(newPath).isNotEqualTo(oldPath);
    assertThat(storage.exists(oldPath)).isFalse();
    assertThat(storage.exists(newPath)).isTrue();

    // 4. One scene on demand.
    succeed(accepted(post(api + "/scenes/" + scene.get("id") + "/voice")));

    // 5. Changing the voice makes everything stale.
    Map<String, Object> profile = JsonPath.read(getJson("/api/v1/voice-profiles"), "$[0]");
    mvc.perform(
            put("/api/v1/voice-profiles/" + profile.get("id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "version", profile.get("version"),
                            "name", "Narrator",
                            "settings",
                                Map.of(
                                    "stability", 0.5,
                                    "similarityBoost", 0.75,
                                    "style", 0.0,
                                    "speed", 1.1,
                                    "speakerBoost", true),
                            "makeDefault", true))))
        .andExpect(status().isOk());
    assertThat((Integer) JsonPath.read(getJson(api + "/voice"), "$.counts.stale")).isEqualTo(16);
    mvc.perform(delete("/api/v1/voice-profiles/" + profile.get("id")))
        .andExpect(status().isConflict());
    mvc.perform(
            put("/api/v1/voice-profiles/" + profile.get("id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "version", 99,
                            "name", "Narrator",
                            "settings",
                                Map.of(
                                    "stability", 2.0,
                                    "similarityBoost", 0.75,
                                    "style", 0.0,
                                    "speed", 1.0,
                                    "speakerBoost", true)))))
        .andExpect(status().isBadRequest());

    // 6. Re-planning scenes removes their audio files.
    succeed(accepted(post(api + "/scenes/generate")));
    assertThat((Integer) JsonPath.read(getJson(api + "/voice"), "$.counts.missing")).isEqualTo(16);
    assertThat(storage.exists(newPath)).isFalse();
    assertThat(Files.exists(storage.resolve("projects/" + projectId + "/audio"))).isTrue();
  }

  private void planScenes(String api) throws Exception {
    succeed(accepted(post(api + "/research")));
    List<String> factIds = JsonPath.read(getJson(api + "/research"), "$.facts[*].id");
    for (String id : factIds) {
      mvc.perform(
              patch(api + "/research/facts/" + id)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"status\":\"VERIFIED\"}"))
          .andExpect(status().isOk());
    }
    succeed(accepted(post(api + "/script/generate")));
    int lock = JsonPath.read(getJson(api + "/script"), "$.current.version");
    mvc.perform(
            post(api + "/script/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d}".formatted(lock)))
        .andExpect(status().isOk());
    succeed(accepted(post(api + "/scenes/generate")));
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

  private String accepted(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request)
        .andExpect(status().isAccepted())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private JobResponse succeed(String jobBody) {
    UUID id = UUID.fromString(JsonPath.read(jobBody, "$.id"));
    JobResponse job =
        await()
            .atMost(Duration.ofSeconds(30))
            .pollInterval(Duration.ofMillis(100))
            .until(() -> jobs.get(id), j -> j.status().isTerminal());
    assertThat(job.status())
        .as("job %s: %s", job.type(), job.errorMessage())
        .isEqualTo(JobStatus.SUCCEEDED);
    return job;
  }

  private String getJson(String url) throws Exception {
    return mvc.perform(get(url))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }
}
