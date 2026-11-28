package com.algocraft.codecraft.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algocraft.codecraft.config.CodecraftProperties;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import com.algocraft.codecraft.service.VideoProjectService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
    value = VideoProjectController.class,
    properties = {
      "codecraft.workspace-path=target/test-workspace",
      "codecraft.video-defaults.language=en",
      "codecraft.video-defaults.resolution-width=1920",
      "codecraft.video-defaults.resolution-height=1080",
      "codecraft.video-defaults.frame-rate=30",
      "codecraft.video-defaults.target-duration-seconds=540"
    })
@EnableConfigurationProperties(CodecraftProperties.class)
class VideoProjectControllerTest {

  @Autowired MockMvc mvc;

  @MockitoBean VideoProjectService service;

  private static ProjectResponse sample(UUID id) {
    return new ProjectResponse(
        id,
        UUID.randomUUID(),
        null,
        "How Java HashMap Works Internally",
        VideoFormat.LONG_FORM,
        540,
        "en",
        AudienceLevel.INTERMEDIATE,
        VisualStyle.MIXED,
        ProjectStatus.DRAFT,
        0,
        Instant.now(),
        Instant.now());
  }

  @Test
  void createReturns201WithLocation() throws Exception {
    UUID id = UUID.randomUUID();
    when(service.create(any())).thenReturn(sample(id));

    mvc.perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"channelId":"%s","title":"How Java HashMap Works Internally"}
                    """
                        .formatted(UUID.randomUUID())))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "http://localhost/api/v1/projects/" + id))
        .andExpect(jsonPath("$.status").value("DRAFT"));
  }

  @Test
  void createValidatesRequest() throws Exception {
    mvc.perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"title":"","language":"English","targetDurationSeconds":-5}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors.channelId").exists())
        .andExpect(jsonPath("$.errors.title").exists())
        .andExpect(jsonPath("$.errors.language").exists())
        .andExpect(jsonPath("$.errors.targetDurationSeconds").exists());
    verifyNoInteractions(service);
  }

  @Test
  void createRejectsUnknownEnumValue() throws Exception {
    mvc.perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"channelId":"%s","title":"T","videoFormat":"VERTICAL"}
                    """
                        .formatted(UUID.randomUUID())))
        .andExpect(status().isBadRequest());
  }

  @Test
  void getUnknownProjectReturns404ProblemDetail() throws Exception {
    UUID id = UUID.randomUUID();
    when(service.get(id)).thenThrow(new ResourceNotFoundException("Project", id));

    mvc.perform(get("/api/v1/projects/" + id))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.detail").value("Project " + id + " was not found"));
  }

  @Test
  void deleteNonDraftReturns409() throws Exception {
    UUID id = UUID.randomUUID();
    doThrow(new ConflictException("Only DRAFT projects can be deleted")).when(service).delete(id);

    mvc.perform(delete("/api/v1/projects/" + id))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.title").value("Conflict"));
  }
}
