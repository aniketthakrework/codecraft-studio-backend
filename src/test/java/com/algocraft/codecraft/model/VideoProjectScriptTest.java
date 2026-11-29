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

class VideoProjectScriptTest {

  private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");

  @Test
  void scriptNeedsFinishedResearch() {
    VideoProject p = project();
    assertThatThrownBy(p::startScript)
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("research");
  }

  @Test
  void generateReviewApprove() {
    VideoProject p = researched();
    p.startScript();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.SCRIPT_GENERATING);
    assertThatThrownBy(p::startScript).hasMessageContaining("already being generated");

    p.completeScript();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.SCRIPT_REVIEW);
    p.approveScript();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.SCRIPT_APPROVED);
    assertThatThrownBy(p::approveScript).isInstanceOf(ConflictException.class);
  }

  @Test
  void editingAnApprovedScriptReturnsItToReview() {
    VideoProject p = researched();
    p.startScript();
    p.completeScript();
    p.approveScript();

    p.reviseScript();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.SCRIPT_REVIEW);
  }

  @Test
  void cannotEditWhileGenerating() {
    VideoProject p = researched();
    p.startScript();
    assertThatThrownBy(p::reviseScript).hasMessageContaining("Wait for script generation");
  }

  @Test
  void approvedScriptCanBeRegenerated() {
    VideoProject p = researched();
    p.startScript();
    p.completeScript();
    p.approveScript();
    p.startScript();
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.SCRIPT_GENERATING);
  }

  @Test
  void abandonFallsBackOnlyWhileGenerating() {
    VideoProject p = researched();
    p.startScript();
    p.abandonScript(ProjectStatus.RESEARCH_READY);
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.RESEARCH_READY);

    p.abandonScript(ProjectStatus.SCRIPT_APPROVED);
    assertThat(p.getStatus()).isEqualTo(ProjectStatus.RESEARCH_READY);
  }

  private static VideoProject researched() {
    VideoProject p = project();
    p.startResearch();
    p.completeResearch("summary", List.of(), NOW);
    return p;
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
