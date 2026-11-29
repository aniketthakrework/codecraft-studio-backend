package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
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
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

/**
 * Visuals end to end, offline: scenes → draw all (code cards, AI SVG diagrams and animations,
 * presenter placeholders) → serve PNGs → change one scene's visual type (stale, redrawn, extra
 * animation frames removed).
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "codecraft.workspace-path=target/test-workspace",
      "codecraft.jobs.poll-interval=200ms",
      "codecraft.ai.text-provider=fake",
      "codecraft.images.provider=fake"
    })
@AutoConfigureMockMvc
class VisualIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;
  @Autowired JsonMapper json;
  @Autowired AssetRepository assets;
  @Autowired WorkspaceStorage storage;

  @Test
  void drawServeAndRedraw() throws Exception {
    String projectId = createProject();
    String api = "/api/v1/projects/" + projectId;

    mvc.perform(get(api + "/visuals"))
        .andExpect(jsonPath("$.blockedReason").value(containsString("Plan the scenes")))
        .andExpect(jsonPath("$.imageProvider").value("fake"));
    planScenes(api);

    // 1. Draw every scene.
    JobResponse drawn = succeed(accepted(post(api + "/assets/generate")));
    assertThat(drawn.result()).containsEntry("scenes", 16).containsEntry("frames", 30);
    assertThat((Map<String, Object>) drawn.result().get("byKind"))
        .containsEntry("CODE_CARD", 3)
        .containsEntry("AI_DIAGRAM", 4)
        .containsEntry("AI_ANIMATION", 7)
        .containsEntry("PLACEHOLDER", 2);

    String visuals = getJson(api + "/visuals");
    assertThat((Integer) JsonPath.read(visuals, "$.counts.ready")).isEqualTo(16);
    assertThat((Integer) JsonPath.read(visuals, "$.counts.placeholders")).isEqualTo(2);
    assertThat((String) JsonPath.read(visuals, "$.scenes[0].kind")).isEqualTo("PLACEHOLDER");
    List<Map<String, Object>> spread = JsonPath.read(visuals, "$.scenes[3].frames");
    assertThat(spread).hasSize(3);
    assertThat(spread).extracting(f -> ((Number) f.get("atFraction")).doubleValue()).containsExactly(0.0, 0.4, 0.75);

    // 2. Frames are served as 1920×1080 PNGs.
    byte[] png =
        mvc.perform(get((String) spread.getFirst().get("url")))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "image/png"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(ImageIO.read(new ByteArrayInputStream(png)).getWidth()).isEqualTo(1920);

    mvc.perform(post(api + "/assets/generate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(containsString("up-to-date")));

    // 3. Turning the animation into an illustration: only that scene is stale and redrawn.
    List<String> oldPaths =
        spread.stream()
            .map(f -> assets.findById(UUID.fromString((String) f.get("assetId"))).orElseThrow().getStoragePath())
            .toList();
    Map<String, Object> scene = JsonPath.read(getJson(api + "/scenes"), "$.scenes[3]");
    mvc.perform(
            put(api + "/scenes/" + scene.get("id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "version", scene.get("version"),
                            "title", scene.get("title"),
                            "narration", scene.get("narration"),
                            "visualType", "IMAGE",
                            "visualPrompt", "Two hands mixing coloured marbles",
                            "requiredAssets", List.of()))))
        .andExpect(status().isOk());
    assertThat((Integer) JsonPath.read(getJson(api + "/visuals"), "$.counts.stale")).isEqualTo(1);

    JobResponse redraw = succeed(accepted(post(api + "/assets/generate")));
    assertThat(redraw.result()).containsEntry("scenes", 1).containsEntry("frames", 1);
    String after = getJson(api + "/visuals");
    assertThat((String) JsonPath.read(after, "$.scenes[3].kind")).isEqualTo("AI_IMAGE");
    assertThat((List<?>) JsonPath.read(after, "$.scenes[3].frames")).hasSize(1);
    assertThat(oldPaths).allMatch(p -> !storage.exists(p));

    // 4. One scene on demand.
    succeed(accepted(post(api + "/scenes/" + scene.get("id") + "/visual")));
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

  private String accepted(MockHttpServletRequestBuilder request) throws Exception {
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
            .atMost(Duration.ofSeconds(60))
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
