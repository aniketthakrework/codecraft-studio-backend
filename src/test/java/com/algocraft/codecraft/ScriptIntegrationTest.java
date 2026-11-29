package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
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
 * Script lifecycle end to end, offline: research → verify facts → generate → edit (new version,
 * then in place) → approve → rewrite one section (approved version kept) → restore.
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
class ScriptIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;
  @Autowired JsonMapper json;

  @Test
  void generateEditApproveRewriteRestore() throws Exception {
    String projectId = createProject();
    String research = "/api/v1/projects/" + projectId + "/research";
    String base = "/api/v1/projects/" + projectId + "/script";

    // Not before research is done.
    mvc.perform(post(base + "/generate")).andExpect(status().isConflict());
    assertThat(awaitJob(mvc.perform(post(research)).andReturn().getResponse().getContentAsString())
            .status())
        .isEqualTo(JobStatus.SUCCEEDED);

    // Not before any fact is verified.
    mvc.perform(post(base + "/generate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Verify")));
    List<String> factIds = JsonPath.read(getJson(research), "$.facts[*].id");
    for (String id : factIds) {
      mvc.perform(
              patch(research + "/facts/" + id)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"status\":\"VERIFIED\"}"))
          .andExpect(status().isOk());
    }

    // 1. Generate (no body at all).
    JobResponse generated = awaitJob(accepted(post(base + "/generate")));
    assertThat(generated.status()).isEqualTo(JobStatus.SUCCEEDED);
    assertThat(generated.result())
        .containsEntry("versionNumber", 1)
        .containsEntry("sections", 11)
        .containsEntry("factsGiven", 14)
        .containsEntry("droppedFactRefs", 0);

    String script = getJson(base);
    assertThat((String) JsonPath.read(script, "$.projectStatus")).isEqualTo("SCRIPT_REVIEW");
    assertThat((Integer) JsonPath.read(script, "$.targetWords")).isEqualTo(1170);
    assertThat((String) JsonPath.read(script, "$.current.origin")).isEqualTo("GENERATED");
    assertThat((Integer) JsonPath.read(script, "$.current.wordCount")).isBetween(1000, 1300);
    assertThat((List<?>) JsonPath.read(script, "$.current.sections[0].factIds")).isEmpty();
    assertThat((List<?>) JsonPath.read(script, "$.facts")).hasSize(14);
    assertThat((List<?>) JsonPath.read(script, "$.facts[0].usedInSections")).isNotEmpty();
    int v1Version = JsonPath.read(script, "$.current.version");

    // 2. Edit: AI output is preserved, so the first edit creates version 2 ...
    Map<String, Object> current = JsonPath.read(script, "$.current");
    mvc.perform(put(base).contentType(MediaType.APPLICATION_JSON).content(edit(current, 99, "x")))
        .andExpect(status().isConflict());
    String v2 =
        mvc.perform(
                put(base)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(edit(current, v1Version, "Ever wondered how HashMap finds a key?")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2))
            .andExpect(jsonPath("$.origin").value("EDITED"))
            .andExpect(jsonPath("$.basedOnVersion").value(1))
            .andReturn()
            .getResponse()
            .getContentAsString();
    // ... and further edits of that hand-edited draft update it in place.
    Map<String, Object> v2Map = JsonPath.read(v2, "$");
    String v2b =
        mvc.perform(
                put(base)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        edit(
                            v2Map,
                            ((Number) v2Map.get("version")).intValue(),
                            "Ever wondered how a HashMap finds your key so fast?")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2))
            .andReturn()
            .getResponse()
            .getContentAsString();

    // 3. Approve.
    int v2Version = JsonPath.read(v2b, "$.version");
    mvc.perform(
            post(base + "/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d}".formatted(v2Version + 5)))
        .andExpect(status().isConflict());
    mvc.perform(
            post(base + "/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d}".formatted(v2Version)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    assertThat((String) JsonPath.read(getJson(base), "$.projectStatus"))
        .isEqualTo("SCRIPT_APPROVED");

    // 4. Rewrite one section: a new version; the approved one stays as it was.
    mvc.perform(
            post(base + "/regenerate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sectionIndex\":40}"))
        .andExpect(status().isBadRequest());
    JobResponse rewritten =
        awaitJob(
            accepted(
                post(base + "/regenerate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"sectionIndex\":4,\"instructions\":\"Make it punchier\"}")));
    assertThat(rewritten.status()).isEqualTo(JobStatus.SUCCEEDED);
    // The canned section cites F99, which the AI was never given: dropped, not guessed.
    assertThat(rewritten.result())
        .containsEntry("versionNumber", 3)
        .containsEntry("sectionIndex", 4)
        .containsEntry("droppedFactRefs", 1);

    String afterRewrite = getJson(base);
    assertThat((String) JsonPath.read(afterRewrite, "$.projectStatus")).isEqualTo("SCRIPT_REVIEW");
    assertThat((String) JsonPath.read(afterRewrite, "$.current.origin"))
        .isEqualTo("SECTION_REGENERATED");
    assertThat((String) JsonPath.read(afterRewrite, "$.current.sections[4].heading"))
        .isEqualTo("Picking a bucket with a bit mask");
    assertThat((List<?>) JsonPath.read(afterRewrite, "$.current.sections[4].factIds")).hasSize(1);
    assertThat((String) JsonPath.read(afterRewrite, "$.current.sections[0].narration"))
        .isEqualTo("Ever wondered how a HashMap finds your key so fast?");
    assertThat((String) JsonPath.read(afterRewrite, "$.current.changeNote"))
        .contains("section 5", "Make it punchier");
    assertThat((List<String>) JsonPath.read(afterRewrite, "$.versions[*].status"))
        .containsExactly("DRAFT", "APPROVED", "DRAFT");

    // 5. Restore version 1 as version 4.
    mvc.perform(post(base + "/versions/1/restore"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.versionNumber").value(4))
        .andExpect(jsonPath("$.origin").value("RESTORED"))
        .andExpect(jsonPath("$.basedOnVersion").value(1))
        .andExpect(jsonPath("$.sections[4].heading").value("From hash to bucket index"));
    mvc.perform(get(base + "/versions/2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    mvc.perform(get(base + "/versions/99")).andExpect(status().isNotFound());
  }

  @Test
  void projectWithoutScriptHasNoCurrentVersion() throws Exception {
    String projectId = createProject();
    mvc.perform(get("/api/v1/projects/" + projectId + "/script"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.current").doesNotExist())
        .andExpect(jsonPath("$.versions").isEmpty())
        .andExpect(jsonPath("$.verifiedFactCount").value(0));
    mvc.perform(get("/api/v1/projects/" + UUID.randomUUID() + "/script"))
        .andExpect(status().isNotFound());
  }

  private String edit(Map<String, Object> version, int lockVersion, String hook) throws Exception {
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> sections = (List<Map<String, Object>>) version.get("sections");
    List<Map<String, Object>> edited =
        sections.stream()
            .map(
                s ->
                    Map.<String, Object>of(
                        "kind", s.get("kind"),
                        "heading", s.get("heading"),
                        "narration", s.get("kind").equals("HOOK") ? hook : s.get("narration"),
                        "factIds", s.get("factIds")))
            .toList();
    return json.writeValueAsString(
        Map.of(
            "version", lockVersion,
            "title", version.get("title"),
            "sections", edited,
            "changeNote", "Sharper hook"));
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
        .andExpect(jsonPath("$.type").value("SCRIPT_GENERATION"))
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private JobResponse awaitJob(String jobBody) {
    UUID id = UUID.fromString(JsonPath.read(jobBody, "$.id"));
    return await()
        .atMost(Duration.ofSeconds(20))
        .pollInterval(Duration.ofMillis(100))
        .until(() -> jobs.get(id), job -> job.status().isTerminal());
  }

  private String getJson(String url) throws Exception {
    return mvc.perform(get(url))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }
}
