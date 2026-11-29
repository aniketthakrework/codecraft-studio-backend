package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

/**
 * Scenes end to end, offline: research → verified facts → approved script → scene plan → edit →
 * re-plan one scene → reorder → delete → script change marks scenes stale.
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
class SceneIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;
  @Autowired JsonMapper json;

  @Test
  void planEditReplanReorderDelete() throws Exception {
    String projectId = createProject();
    String api = "/api/v1/projects/" + projectId;
    String base = api + "/scenes";

    // No scenes before an approved script.
    mvc.perform(get(base))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.blockedReason").value(containsString("approve a script")))
        .andExpect(jsonPath("$.scenes").isEmpty());
    mvc.perform(post(base + "/generate")).andExpect(status().isConflict());

    succeed(mvc.perform(post(api + "/research")).andReturn().getResponse().getContentAsString());
    List<String> factIds = JsonPath.read(getJson(api + "/research"), "$.facts[*].id");
    for (String id : factIds) {
      mvc.perform(
              patch(api + "/research/facts/" + id)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"status\":\"VERIFIED\"}"))
          .andExpect(status().isOk());
    }
    succeed(
        mvc.perform(post(api + "/script/generate")).andReturn().getResponse().getContentAsString());
    mvc.perform(post(base + "/generate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(containsString("Approve script version 1")));
    int scriptLock = JsonPath.read(getJson(api + "/script"), "$.current.version");
    mvc.perform(
            post(api + "/script/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d}".formatted(scriptLock)))
        .andExpect(status().isOk());

    // 1. Plan: the whole script, word for word, across 16 scenes.
    JobResponse planned = succeed(accepted(post(base + "/generate")));
    assertThat(planned.result()).containsEntry("scenes", 16);
    assertThat(planned.result().get("sceneWords")).isEqualTo(planned.result().get("scriptWords"));

    String scenes = getJson(base);
    assertThat((Boolean) JsonPath.read(scenes, "$.stale")).isFalse();
    assertThat((Integer) JsonPath.read(scenes, "$.scenesFromVersion")).isEqualTo(1);
    assertThat((Integer) JsonPath.read(scenes, "$.totalSeconds")).isBetween(500, 580);
    assertThat((String) JsonPath.read(scenes, "$.scenes[0].visualType")).isEqualTo("PRESENTER");
    assertThat((Integer) JsonPath.read(scenes, "$.scenes[0].sectionIndex")).isZero();
    assertThat((List<?>) JsonPath.read(scenes, "$.scenes[?(@.visualType == 'CODE_DEMO')].codeSnippet"))
        .hasSize(3)
        .doesNotContainNull();
    assertThat((List<?>) JsonPath.read(scenes, "$.scenes[*].warnings[*]")).isEmpty();
    assertThat((Object) JsonPath.read(scenes, "$.blockedReason")).isNull();

    // 2. Edit scene 3: a code demo without code gets a warning; duration follows the narration.
    Map<String, Object> third = JsonPath.read(scenes, "$.scenes[2]");
    String sceneId = (String) third.get("id");
    String editBody =
        json.writeValueAsString(
            Map.of(
                "version", third.get("version"),
                "title", "Buckets, briefly",
                "narration", "Underneath, a HashMap is an array of sixteen buckets.",
                "visualType", "CODE_DEMO",
                "visualPrompt", "Show the table field.",
                "requiredAssets", List.of()));
    mvc.perform(put(base + "/" + sceneId).contentType(MediaType.APPLICATION_JSON).content(editBody))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.edited").value(true))
        .andExpect(jsonPath("$.durationSeconds").value(4))
        .andExpect(jsonPath("$.warnings[0]").value(containsString("without a code snippet")));
    mvc.perform(put(base + "/" + sceneId).contentType(MediaType.APPLICATION_JSON).content(editBody))
        .andExpect(status().isConflict());

    // 3. Re-plan that scene's visual: narration is kept.
    JobResponse replanned =
        succeed(
            accepted(
                post(base + "/" + sceneId + "/regenerate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"instructions\":\"Animate it\"}")));
    assertThat(replanned.result()).containsEntry("sequenceNumber", 3);
    String afterReplan = getJson(base);
    assertThat((String) JsonPath.read(afterReplan, "$.scenes[2].title"))
        .isEqualTo("Mask the hash, pick the bucket");
    assertThat((String) JsonPath.read(afterReplan, "$.scenes[2].narration"))
        .isEqualTo("Underneath, a HashMap is an array of sixteen buckets.");
    assertThat((List<?>) JsonPath.read(afterReplan, "$.scenes[2].warnings")).isEmpty();

    // 4. Reorder: every scene exactly once.
    List<String> ids = new ArrayList<>(JsonPath.read(afterReplan, "$.scenes[*].id"));
    mvc.perform(
            put(base + "/order")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("sceneIds", ids.subList(0, 3)))))
        .andExpect(status().isBadRequest());
    Collections.swap(ids, 0, 1);
    mvc.perform(
            put(base + "/order")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("sceneIds", ids))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.scenes[0].id").value(ids.get(0)))
        .andExpect(jsonPath("$.scenes[0].sequenceNumber").value(1));

    // 5. Delete renumbers the rest.
    mvc.perform(delete(base + "/" + ids.get(0))).andExpect(status().isNoContent());
    String afterDelete = getJson(base);
    assertThat((List<Integer>) JsonPath.read(afterDelete, "$.scenes[*].sequenceNumber"))
        .hasSize(15)
        .startsWith(1, 2, 3)
        .endsWith(15);

    // 6. A new script version makes the scenes stale.
    Map<String, Object> current = JsonPath.read(getJson(api + "/script"), "$.current");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> sections = (List<Map<String, Object>>) current.get("sections");
    mvc.perform(
            put(api + "/script")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "version", current.get("version"),
                            "title", "HashMap, inside out",
                            "sections",
                                sections.stream()
                                    .map(
                                        s ->
                                            Map.of(
                                                "kind", s.get("kind"),
                                                "heading", s.get("heading"),
                                                "narration", s.get("narration"),
                                                "factIds", s.get("factIds")))
                                    .toList()))))
        .andExpect(status().isOk());
    mvc.perform(get(base))
        .andExpect(jsonPath("$.stale").value(true))
        .andExpect(jsonPath("$.scriptVersion").value(2))
        .andExpect(jsonPath("$.blockedReason").value(containsString("Approve script version 2")));
  }

  @Test
  void unknownSceneIs404() throws Exception {
    String projectId = createProject();
    mvc.perform(
            post("/api/v1/projects/%s/scenes/%s/regenerate".formatted(projectId, UUID.randomUUID())))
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

  private String accepted(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request)
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.type").value("SCENE_GENERATION"))
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private JobResponse succeed(String jobBody) {
    UUID id = UUID.fromString(JsonPath.read(jobBody, "$.id"));
    JobResponse job =
        await()
            .atMost(Duration.ofSeconds(20))
            .pollInterval(Duration.ofMillis(100))
            .until(() -> jobs.get(id), j -> j.status().isTerminal());
    assertThat(job.status()).as("job %s: %s", job.type(), job.errorMessage()).isEqualTo(JobStatus.SUCCEEDED);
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
