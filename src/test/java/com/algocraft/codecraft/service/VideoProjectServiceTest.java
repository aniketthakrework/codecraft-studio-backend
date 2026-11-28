package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.config.CodecraftProperties;
import com.algocraft.codecraft.dto.request.CreateProjectRequest;
import com.algocraft.codecraft.dto.request.UpdateProjectRequest;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import com.algocraft.codecraft.repository.TopicRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class VideoProjectServiceTest {

  @Mock VideoProjectRepository projects;
  @Mock TopicRepository topics;
  @Mock ChannelService channels;

  VideoProjectService service;
  Channel channel;
  UUID channelId = UUID.randomUUID();

  private static UpdateProjectRequest updateRequest(long version) {
    return new UpdateProjectRequest(
        null,
        "New title",
        VideoFormat.LONG_FORM,
        600,
        "en",
        AudienceLevel.JUNIOR,
        VisualStyle.CODE_DEMO,
        version);
  }

  @BeforeEach
  void setUp() {
    var props =
        new CodecraftProperties(
            Path.of("ws"), null, new CodecraftProperties.VideoDefaults("en", 1920, 1080, 30, 540));
    service = new VideoProjectService(projects, topics, channels, props);
    channel = new Channel("Algo Craft", null, null, null, "en-US");
    ReflectionTestUtils.setField(channel, "id", channelId);
  }

  @Test
  void createAppliesDefaultsForOmittedFields() {
    when(channels.require(channelId)).thenReturn(channel);
    when(projects.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

    ProjectResponse response =
        service.create(
            new CreateProjectRequest(
                channelId,
                null,
                "  How Java HashMap Works Internally ",
                null,
                null,
                null,
                null,
                null));

    assertThat(response.title()).isEqualTo("How Java HashMap Works Internally");
    assertThat(response.status()).isEqualTo(ProjectStatus.DRAFT);
    assertThat(response.videoFormat()).isEqualTo(VideoFormat.LONG_FORM);
    assertThat(response.targetDurationSeconds()).isEqualTo(540);
    assertThat(response.language()).isEqualTo("en-US");
    assertThat(response.audienceLevel()).isEqualTo(AudienceLevel.INTERMEDIATE);
    assertThat(response.visualStyle()).isEqualTo(VisualStyle.MIXED);
    assertThat(response.channelId()).isEqualTo(channelId);
    assertThat(response.topicId()).isNull();
  }

  @Test
  void createFailsForUnknownTopic() {
    UUID topicId = UUID.randomUUID();
    when(channels.require(channelId)).thenReturn(channel);
    when(topics.findById(topicId)).thenReturn(Optional.empty());

    assertThatThrownBy(() ->
            service.create(
                new CreateProjectRequest(channelId, topicId, "T", null, null, null, null, null)))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void updateRejectsStaleVersion() {
    VideoProject project = draft();
    ReflectionTestUtils.setField(project, "version", 3L);
    when(projects.findById(project.getId())).thenReturn(Optional.of(project));

    assertThatThrownBy(() -> service.update(project.getId(), updateRequest(2L)))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("expected version 2, current 3");
  }

  @Test
  void updateRejectsExportedProject() {
    VideoProject project = draft();
    ReflectionTestUtils.setField(project, "status", ProjectStatus.EXPORTED);
    when(projects.findById(project.getId())).thenReturn(Optional.of(project));

    assertThatThrownBy(() -> service.update(project.getId(), updateRequest(0L)))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("EXPORTED");
  }

  @Test
  void deleteOnlyAllowedForDrafts() {
    VideoProject project = draft();
    ReflectionTestUtils.setField(project, "status", ProjectStatus.SCRIPT_REVIEW);
    when(projects.findById(project.getId())).thenReturn(Optional.of(project));

    assertThatThrownBy(() -> service.delete(project.getId())).isInstanceOf(ConflictException.class);
    verify(projects, never()).delete(any(VideoProject.class));
  }

  @Test
  void deleteDraft() {
    VideoProject project = draft();
    when(projects.findById(project.getId())).thenReturn(Optional.of(project));

    service.delete(project.getId());

    verify(projects).delete(project);
  }

  private VideoProject draft() {
    VideoProject p =
        new VideoProject(
            channel,
            null,
            "T",
            VideoFormat.LONG_FORM,
            540,
            "en",
            AudienceLevel.BEGINNER,
            VisualStyle.MIXED);
    ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
    return p;
  }
}
