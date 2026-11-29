package com.algocraft.codecraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.render.FfmpegLocator;
import com.algocraft.codecraft.service.voice.FakeVoiceGenerationProvider;
import com.algocraft.codecraft.service.voice.SpeechRequest;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

/**
 * The whole pipeline down to an MP4 with the real FFmpeg (skipped without it), at a small size so
 * it stays quick: research → script → 3 scenes → narration → visuals → render → review → approve,
 * then an edit makes the video out of date.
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
class RenderIntegrationTest {

  private static final String CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;
  @Autowired WorkflowJobService jobs;
  @Autowired JsonMapper json;
  @Autowired FfmpegLocator ffmpeg;

  @Test
  void renderReviewApprove() throws Exception {
    assumeThat(ffmpeg.ffmpeg()).as("FFmpeg installed").isPresent();
    String projectId = createProject();
    String api = "/api/v1/projects/" + projectId;

    mvc.perform(get(api + "/render"))
        .andExpect(jsonPath("$.ready").value(false))
        .andExpect(jsonPath("$.checklist[0].key").value("script"))
        .andExpect(jsonPath("$.video").doesNotExist());
    mvc.perform(post(api + "/render")).andExpect(status().isConflict());

    planScenes(api);
    // Keep the render quick: 3 scenes (presenter, diagram, diagram).
    List<String> sceneIds = JsonPath.read(getJson(api + "/scenes"), "$.scenes[*].id");
    for (String id : sceneIds.subList(3, sceneIds.size())) {
      mvc.perform(delete(api + "/scenes/" + id)).andExpect(status().isNoContent());
    }
    mvc.perform(post(api + "/render"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value(containsString("need narration")));
    succeed(accepted(post(api + "/voice/generate")));
    succeed(accepted(post(api + "/assets/generate")));
    mvc.perform(get(api + "/render")).andExpect(jsonPath("$.ready").value(true));

    // Background music: audio only, with a license note.
    mvc.perform(
            multipart(api + "/music")
                .file(new MockMultipartFile("file", "notes.txt", "text/plain", "not audio".getBytes())))
        .andExpect(status().isBadRequest());
    mvc.perform(
            multipart(api + "/music")
                .file(new MockMultipartFile("file", "fake.mp3", "audio/mpeg", "not audio either".getBytes())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value(containsString("could not be read as audio")));
    byte[] tune =
        new FakeVoiceGenerationProvider(300)
            .synthesize(new SpeechRequest("la la la la la la la la", null, null, null, null, null))
            .audio();
    mvc.perform(
            multipart(api + "/music")
                .file(new MockMultipartFile("file", "Calm Loop.wav", "audio/wav", tune))
                .param("license", "Original composition")
                .param("volume", "0.2"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.originalName").value("Calm Loop.wav"))
        .andExpect(jsonPath("$.license").value("Original composition"))
        .andExpect(jsonPath("$.volume").value(0.2));

    // Render.
    JobResponse rendered = succeed(accepted(post(api + "/render")));
    assertThat(rendered.result()).containsEntry("scenes", 3).containsEntry("width", 320).containsEntry("music", true);

    String render = getJson(api + "/render");
    assertThat((String) JsonPath.read(render, "$.projectStatus")).isEqualTo("VIDEO_REVIEW");
    assertThat((Boolean) JsonPath.read(render, "$.video.stale")).isFalse();
    long durationMs = ((Number) JsonPath.read(render, "$.video.durationMs")).longValue();
    assertThat(durationMs).isBetween(100_000L, 400_000L);
    String videoUrl = JsonPath.read(render, "$.video.url");
    mvc.perform(get(videoUrl).header("Range", "bytes=0-1023"))
        .andExpect(status().isPartialContent())
        .andExpect(header().string("Content-Type", "video/mp4"));
    String srt =
        mvc.perform(get((String) JsonPath.read(render, "$.video.subtitlesUrl")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(srt).startsWith("1\n00:00:00,");
    mvc.perform(get((String) JsonPath.read(render, "$.video.subtitlesVttUrl")))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("text/vtt")))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(containsString("WEBVTT\n\n1\n00:00:00.")));

    // Changing the music level makes the video out of date; changing it back does not.
    mvc.perform(patch(api + "/music").contentType(MediaType.APPLICATION_JSON).content("{\"volume\":0.3}"))
        .andExpect(status().isOk());
    mvc.perform(get(api + "/render")).andExpect(jsonPath("$.video.stale").value(true));
    mvc.perform(patch(api + "/music").contentType(MediaType.APPLICATION_JSON).content("{\"volume\":0.2}"))
        .andExpect(status().isOk());
    mvc.perform(get(api + "/render")).andExpect(jsonPath("$.video.stale").value(false));

    // Thumbnail from a scene frame.
    String thumb = getJson(api + "/thumbnail");
    assertThat((Object) JsonPath.read(thumb, "$.thumbnail")).isNull();
    assertThat((List<?>) JsonPath.read(thumb, "$.candidates")).isNotEmpty();
    assertThat((String) JsonPath.read(thumb, "$.candidates[0].kind")).isEqualTo("AI_DIAGRAM");
    String made =
        mvc.perform(
                post(api + "/thumbnail")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"text\":\"HashMap, inside out\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.thumbnail.text").value("HashMap, inside out"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    byte[] png =
        mvc.perform(get((String) JsonPath.read(made, "$.thumbnail.url")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png)).getWidth()).isEqualTo(1280);
    mvc.perform(
            post(api + "/thumbnail")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"x\",\"frameAssetId\":\"%s\"}".formatted(UUID.randomUUID())))
        .andExpect(status().isBadRequest());

    // Approve the video.
    mvc.perform(post(api + "/approve"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));

    // Editing a scene's narration makes narration (and so the video) out of date.
    Map<String, Object> scene = JsonPath.read(getJson(api + "/scenes"), "$.scenes[0]");
    mvc.perform(
            put(api + "/scenes/" + scene.get("id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "version", scene.get("version"),
                            "title", scene.get("title"),
                            "narration", "A shorter opening line.",
                            "visualType", scene.get("visualType"),
                            "visualPrompt", scene.get("visualPrompt"),
                            "requiredAssets", List.of()))))
        .andExpect(status().isOk());
    succeed(accepted(post(api + "/voice/generate")));
    mvc.perform(get(api + "/render"))
        .andExpect(jsonPath("$.ready").value(true))
        .andExpect(jsonPath("$.video.stale").value(true));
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
