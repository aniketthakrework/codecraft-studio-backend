package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.service.job.JobFinishedEvent;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ResearchServiceTest {

  @Mock VideoProjectRepository projects;
  @InjectMocks ResearchService service;

  private final UUID projectId = UUID.randomUUID();

  @Test
  void failedOrCancelledResearchJobReleasesTheProject() {
    VideoProject project = researching();
    when(projects.findById(projectId)).thenReturn(Optional.of(project));

    service.onJobFinished(
        new JobFinishedEvent(UUID.randomUUID(), JobType.RESEARCH_GENERATION, projectId, JobStatus.CANCELLED));

    assertThat(project.getStatus()).isEqualTo(ProjectStatus.DRAFT);
  }

  @Test
  void ignoresSuccessfulAndUnrelatedJobs() {
    service.onJobFinished(
        new JobFinishedEvent(UUID.randomUUID(), JobType.RESEARCH_GENERATION, projectId, JobStatus.SUCCEEDED));
    service.onJobFinished(
        new JobFinishedEvent(UUID.randomUUID(), JobType.TOPIC_GENERATION, projectId, JobStatus.FAILED));

    verify(projects, never()).findById(projectId);
  }

  private static VideoProject researching() {
    VideoProject p =
        new VideoProject(
            new Channel("Algo Craft", null, null, null, "en"),
            null,
            "T",
            VideoFormat.LONG_FORM,
            540,
            "en",
            AudienceLevel.JUNIOR,
            VisualStyle.MIXED);
    p.startResearch();
    return p;
  }
}
