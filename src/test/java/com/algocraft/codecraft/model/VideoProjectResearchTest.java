package com.algocraft.codecraft.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class VideoProjectResearchTest {

  private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");

  @Test
  void researchMovesDraftThroughResearchingToReady() {
    VideoProject p = project();
    p.startResearch();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.RESEARCHING);

    p.completeResearch("summary", List.of("Intro", "Summary"), NOW);
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.RESEARCH_READY);
    assertThat(p.getResearchOutline()).containsExactly("Intro", "Summary");
  }

  @Test
  void cannotStartWhileAlreadyRunning() {
    VideoProject p = project();
    p.startResearch();
    assertThatThrownBy(p::startResearch)
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("already running");
  }

  @Test
  void cannotResearchOnceScriptingHasStarted() {
    VideoProject p = project();
    ReflectionTestUtils.setField(p, "status", ProjectStatus.SCRIPT_REVIEW);
    assertThatThrownBy(p::startResearch).isInstanceOf(ConflictException.class);
  }

  @Test
  void abandonedFirstRunReturnsToDraft() {
    VideoProject p = project();
    p.startResearch();
    p.abandonResearch();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.DRAFT);
  }

  @Test
  void abandonedRerunKeepsEarlierResearch() {
    VideoProject p = project();
    p.startResearch();
    p.completeResearch("summary", List.of(), NOW);
    p.startResearch();
    p.abandonResearch();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.RESEARCH_READY);
  }

  private static VideoProject project() {
    return new VideoProject(
        new Channel("Algo Craft", null, null, null, "en"),
        null,
        "How Java HashMap Works Internally",
        VideoFormat.LONG_FORM,
        540,
        "en",
        AudienceLevel.JUNIOR,
        VisualStyle.MIXED);
  }
}
