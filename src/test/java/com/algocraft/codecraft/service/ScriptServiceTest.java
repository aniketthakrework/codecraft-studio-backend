package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.ScriptOrigin;
import com.algocraft.codecraft.model.enums.ScriptSectionKind;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.service.ScriptService.FactInput;
import com.algocraft.codecraft.service.job.JobFinishedEvent;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ScriptServiceTest {

  @Mock VideoProjectRepository projects;
  @Mock ScriptRepository scripts;
  @InjectMocks ScriptService service;

  private final UUID projectId = UUID.randomUUID();

  @Test
  void failedFirstGenerationReturnsToResearchReady() {
    VideoProject project = generating();
    ReflectionTestUtils.setField(project, "id", projectId);
    when(projects.findById(projectId)).thenReturn(Optional.of(project));
    when(scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId))
        .thenReturn(Optional.empty());

    service.onJobFinished(event(JobType.SCRIPT_GENERATION, JobStatus.FAILED));

    assertThat(project.getStatus()).isEqualTo(ProjectStatus.RESEARCH_READY);
  }

  @Test
  void cancelledRegenerationKeepsTheApprovedScriptApproved() {
    VideoProject project = generating();
    Script approved =
        new Script(
            projectId,
            1,
            ScriptOrigin.GENERATED,
            "T",
            List.of(new ScriptSection(ScriptSectionKind.HOOK, "H", "words", null)),
            null,
            null,
            null,
            Map.of());
    approved.approve(Instant.now());
    ReflectionTestUtils.setField(project, "id", projectId);
    when(projects.findById(projectId)).thenReturn(Optional.of(project));
    when(scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId))
        .thenReturn(Optional.of(approved));

    service.onJobFinished(event(JobType.SCRIPT_GENERATION, JobStatus.CANCELLED));

    assertThat(project.getStatus()).isEqualTo(ProjectStatus.SCRIPT_APPROVED);
  }

  @Test
  void ignoresSuccessfulAndUnrelatedJobs() {
    service.onJobFinished(event(JobType.SCRIPT_GENERATION, JobStatus.SUCCEEDED));
    service.onJobFinished(event(JobType.RESEARCH_GENERATION, JobStatus.FAILED));
    verify(projects, never()).findById(projectId);
  }

  @Test
  void factRefsAreNumberedInResearchOrder() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    var refs =
        ScriptService.factRefs(List.of(new FactInput(a, "x", null), new FactInput(b, "y", null)));
    assertThat(refs).containsExactly(Map.entry("F1", a), Map.entry("F2", b));
  }

  private JobFinishedEvent event(JobType type, JobStatus status) {
    return new JobFinishedEvent(UUID.randomUUID(), type, projectId, status);
  }

  private static VideoProject generating() {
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
    p.completeResearch("s", List.of(), Instant.now());
    p.startScript();
    return p;
  }
}
