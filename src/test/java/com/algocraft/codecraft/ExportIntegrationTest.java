package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;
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
import com.algocraft.codecraft.service.render.FfmpegLocator;
import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * Publishing end to end (real FFmpeg, small render): approved video → AI metadata with chapters
 * and sources → edit → thumbnail → export package with the seven PLAN.md files.
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "codecraft.workspace-path=target/test-workspace",
      "codecraft.jobs.poll-interval=200ms",
      "codecraft.ai.text-provider=fake",
      "codecraft.voice.provider=fake",
      "codecraft.images.provider=fake",
      "codecraft.render.width=320",
      "codecraft.render.height=180",
      "codecraft.render.fps=10",
      "codecraft.render.preset=ultrafast",
      "codecraft.render.crf=32",
      "codecraft.render.audio-bitrate=64k"
    })
@AutoConfigureMockMvc
class ExportIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;
  @Autowired JsonMapper json;
  @Autowired FfmpegLocator ffmpeg;

  @Test
  void metadataThumbnailAndExport() throws Exception {
    assumeThat(ffmpeg.ffmpeg()).as("FFmpeg installed").isPresent();
    String projectId = createProject();
    String api = "/api/v1/projects/" + projectId;

    mvc.perform(post(api + "/metadata/generate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(containsString("Approve the script")));
    approvedVideo(api);

    // 1. AI metadata; chapters come from the three scenes' sections, sources from verified facts.
    succeed(accepted(post(api + "/metadata/generate")));
    String meta = getJson(api + "/metadata");
    assertThat((String) JsonPath.read(meta, "$.metadata.title")).startsWith("How Java HashMap Works Internally");
    assertThat((List<?>) JsonPath.read(meta, "$.metadata.titleOptions")).hasSize(4);
    List<Map<String, Object>> chapters = JsonPath.read(meta, "$.chapters");
    assertThat(chapters).hasSize(3);
    assertThat(chapters.getFirst()).containsEntry("time", "0:00");
    assertThat((String) chapters.getFirst().get("title")).isEqualTo("What really happens when you call put");
    assertThat((List<?>) JsonPath.read(meta, "$.sources")).hasSize(4);
    String full = JsonPath.read(meta, "$.fullDescription");
    assertThat(full).contains("\n\nChapters\n0:00 ", "\nSources\n- ", "#Java #HashMap #DataStructures");
    assertThat((List<?>) JsonPath.read(meta, "$.warnings")).isEmpty();

    // 2. Edit: pick another title, drop the sources.
    int version = JsonPath.read(meta, "$.metadata.version");
    String edited =
        json.writeValueAsString(
            Map.of(
                "version", version,
                "title", "What Really Happens When You Call HashMap.put()",
                "description", "A short description.",
                "tags", List.of("java hashmap", "Java HashMap", "hashmap internals"),
                "hashtags", List.of("#Java", "#HashMap"),
                "includeChapters", true,
                "includeSources", false));
    mvc.perform(put(api + "/metadata").contentType(MediaType.APPLICATION_JSON).content(edited))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.metadata.edited").value(true))
        .andExpect(jsonPath("$.metadata.tags.length()").value(2))
        .andExpect(jsonPath("$.fullDescription").value(org.hamcrest.Matchers.not(containsString("Sources"))));
    mvc.perform(put(api + "/metadata").contentType(MediaType.APPLICATION_JSON).content(edited))
        .andExpect(status().isConflict());

    // 3. Export needs a thumbnail.
    mvc.perform(post(api + "/export"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(containsString("thumbnail")));
    mvc.perform(
            post(api + "/thumbnail")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"HashMap, inside out\"}"))
        .andExpect(status().isOk());
    mvc.perform(get(api + "/export")).andExpect(jsonPath("$.ready").value(true));

    // 4. Export.
    JobResponse exported = succeed(accepted(post(api + "/export")));
    assertThat(exported.result()).containsEntry("files", 7);
    String export = getJson(api + "/export");
    assertThat((String) JsonPath.read(export, "$.projectStatus")).isEqualTo("EXPORTED");
    assertThat((List<String>) JsonPath.read(export, "$.latest.files[*].name"))
        .containsExactly(
            "final-video.mp4", "thumbnail.png", "subtitles.srt", "title.txt", "description.txt", "tags.txt",
            "production-metadata.json");
    Path folder = Path.of((String) JsonPath.read(export, "$.latest.folder"));
    assertThat(folder.getFileName().toString()).startsWith("how-java-hashmap-works-internally-");
    assertThat(Files.size(folder.resolve("final-video.mp4"))).isPositive();

    assertThat(download(api, "title.txt")).isEqualTo("What Really Happens When You Call HashMap.put()\n");
    assertThat(download(api, "tags.txt")).isEqualTo("java hashmap, hashmap internals\n");
    assertThat(download(api, "description.txt")).startsWith("A short description.\n\nChapters\n0:00 ");
    String production = download(api, "production-metadata.json");
    assertThat((Integer) JsonPath.read(production, "$.scenes.count")).isEqualTo(3);
    assertThat((String) JsonPath.read(production, "$.channel")).isEqualTo("Algo Craft by Aniket");
    assertThat((List<?>) JsonPath.read(production, "$.chapters")).hasSize(3);
    mvc.perform(get(api + "/export/files/../../secret.txt")).andExpect(status().is4xxClientError());
    mvc.perform(get(api + "/export/files/other.txt")).andExpect(status().isNotFound());

    // Exported projects are locked against edits.
    mvc.perform(post(api + "/script/generate")).andExpect(status().isConflict());
  }

  private void approvedVideo(String api) throws Exception {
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
    List<String> sceneIds = JsonPath.read(getJson(api + "/scenes"), "$.scenes[*].id");
    for (String id : sceneIds.subList(3, sceneIds.size())) {
      mvc.perform(delete(api + "/scenes/" + id)).andExpect(status().isNoContent());
    }
    succeed(accepted(post(api + "/voice/generate")));
    succeed(accepted(post(api + "/assets/generate")));
    succeed(accepted(post(api + "/render")));
    mvc.perform(post(api + "/approve")).andExpect(status().isOk());
  }

  private String download(String api, String name) throws Exception {
    return mvc.perform(get(api + "/export/files/" + name))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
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
            .atMost(Duration.ofSeconds(120))
            .pollInterval(Duration.ofMillis(200))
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
