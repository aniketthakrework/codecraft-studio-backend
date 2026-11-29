package com.algocraft.codecraft.model;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "video_projects")
public class VideoProject extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "channel_id", nullable = false)
  private Channel channel;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "topic_id")
  private Topic topic;

  @Column(nullable = false)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(name = "video_format", nullable = false, length = 20)
  private VideoFormat videoFormat;

  @Column(name = "target_duration_seconds", nullable = false)
  private int targetDurationSeconds;

  @Column(nullable = false, length = 10)
  private String language;

  @Enumerated(EnumType.STRING)
  @Column(name = "audience_level", nullable = false, length = 30)
  private AudienceLevel audienceLevel;

  @Enumerated(EnumType.STRING)
  @Column(name = "visual_style", nullable = false, length = 30)
  private VisualStyle visualStyle;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ProjectStatus status = ProjectStatus.DRAFT;

  @Column(name = "research_summary", columnDefinition = "text")
  private String researchSummary;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "research_outline", nullable = false, columnDefinition = "jsonb")
  private List<String> researchOutline = new ArrayList<>();

  @Column(name = "research_completed_at")
  private Instant researchCompletedAt;

  /** Research can be (re)run before scripting starts, or after a revision request or failure. */
  private static final Set<ProjectStatus> RESEARCHABLE =
      EnumSet.of(
          ProjectStatus.DRAFT,
          ProjectStatus.RESEARCH_READY,
          ProjectStatus.REQUIRES_REVISION,
          ProjectStatus.FAILED);

  protected VideoProject() {}

  public void startResearch() {
    if (status == ProjectStatus.RESEARCHING) {
      throw new ConflictException("Research is already running for this project");
    }
    if (!RESEARCHABLE.contains(status)) {
      throw new ConflictException(
          "Research can only be started from %s (current status: %s)".formatted(RESEARCHABLE, status));
    }
    status = ProjectStatus.RESEARCHING;
  }

  public void completeResearch(String summary, List<String> outline, Instant now) {
    this.researchSummary = summary;
    this.researchOutline = new ArrayList<>(outline);
    this.researchCompletedAt = now;
    this.status = ProjectStatus.RESEARCH_READY;
  }

  /** A research job failed or was cancelled: fall back to the last usable state. */
  public void abandonResearch() {
    if (status == ProjectStatus.RESEARCHING) {
      status = researchCompletedAt != null ? ProjectStatus.RESEARCH_READY : ProjectStatus.DRAFT;
    }
  }

  /** A script can be (re)generated once research is done, including over an approved script. */
  private static final Set<ProjectStatus> SCRIPTABLE =
      EnumSet.of(
          ProjectStatus.RESEARCH_READY,
          ProjectStatus.SCRIPT_REVIEW,
          ProjectStatus.SCRIPT_APPROVED,
          ProjectStatus.REQUIRES_REVISION,
          ProjectStatus.FAILED,
          ProjectStatus.VIDEO_REVIEW,
          ProjectStatus.APPROVED);

  public void startScript() {
    if (status == ProjectStatus.SCRIPT_GENERATING) {
      throw new ConflictException("A script is already being generated for this project");
    }
    if (researchCompletedAt == null) {
      throw new ConflictException("Run research for this project before generating a script");
    }
    if (!SCRIPTABLE.contains(status)) {
      throw new ConflictException(
          "A script can only be generated from %s (current status: %s)"
              .formatted(SCRIPTABLE, status));
    }
    status = ProjectStatus.SCRIPT_GENERATING;
  }

  /** A new script version is ready for review. */
  public void completeScript() {
    status = ProjectStatus.SCRIPT_REVIEW;
  }

  public void approveScript() {
    if (status != ProjectStatus.SCRIPT_REVIEW) {
      throw new ConflictException(
          "Only a script in review can be approved (current status: %s)".formatted(status));
    }
    status = ProjectStatus.SCRIPT_APPROVED;
  }

  /** Called before a person changes the script; an approved script goes back to review. */
  public void reviseScript() {
    if (status == ProjectStatus.SCRIPT_GENERATING) {
      throw new ConflictException("Wait for script generation to finish before changing the script");
    }
    if (status.isLocked()) {
      throw new ConflictException("Project in status %s can no longer be edited".formatted(status));
    }
    if (status == ProjectStatus.SCRIPT_APPROVED
        || status == ProjectStatus.VIDEO_REVIEW
        || status == ProjectStatus.APPROVED) {
      status = ProjectStatus.SCRIPT_REVIEW;
    }
  }

  /** A video can be rendered once the script is approved, and re-rendered after review. */
  private static final Set<ProjectStatus> RENDERABLE =
      EnumSet.of(
          ProjectStatus.SCRIPT_APPROVED,
          ProjectStatus.READY_TO_RENDER,
          ProjectStatus.VIDEO_REVIEW,
          ProjectStatus.APPROVED,
          ProjectStatus.REQUIRES_REVISION,
          ProjectStatus.FAILED);

  public void startRender() {
    if (status == ProjectStatus.RENDERING) {
      throw new ConflictException("The video is already being rendered");
    }
    if (!RENDERABLE.contains(status)) {
      throw new ConflictException(
          "The video can only be rendered from %s (current status: %s)".formatted(RENDERABLE, status));
    }
    status = ProjectStatus.RENDERING;
  }

  public void completeRender() {
    status = ProjectStatus.VIDEO_REVIEW;
  }

  /** A render failed or was cancelled: back to review if an earlier video exists. */
  public void abandonRender(boolean hasVideo) {
    if (status == ProjectStatus.RENDERING) {
      status = hasVideo ? ProjectStatus.VIDEO_REVIEW : ProjectStatus.SCRIPT_APPROVED;
    }
  }

  /** An approved video was packaged for upload; exporting again is allowed. */
  public void markExported() {
    if (status != ProjectStatus.APPROVED && status != ProjectStatus.EXPORTED) {
      throw new ConflictException(
          "Only an approved video can be exported (current status: %s)".formatted(status));
    }
    status = ProjectStatus.EXPORTED;
  }

  public void approveVideo() {
    if (status != ProjectStatus.VIDEO_REVIEW) {
      throw new ConflictException(
          "Only a video in review can be approved (current status: %s)".formatted(status));
    }
    status = ProjectStatus.APPROVED;
  }

  /** A script job failed or was cancelled: return to the state the existing script implies. */
  public void abandonScript(ProjectStatus fallback) {
    if (status == ProjectStatus.SCRIPT_GENERATING) {
      status = fallback;
    }
  }

  public VideoProject(
      Channel channel,
      Topic topic,
      String title,
      VideoFormat videoFormat,
      int targetDurationSeconds,
      String language,
      AudienceLevel audienceLevel,
      VisualStyle visualStyle) {
    this.channel = channel;
    applyDetails(
        topic, title, videoFormat, targetDurationSeconds, language, audienceLevel, visualStyle);
  }

  public void updateDetails(
      Topic topic,
      String title,
      VideoFormat videoFormat,
      int targetDurationSeconds,
      String language,
      AudienceLevel audienceLevel,
      VisualStyle visualStyle) {
    if (status.isLocked()) {
      throw new ConflictException("Project in status %s can no longer be edited".formatted(status));
    }
    applyDetails(
        topic, title, videoFormat, targetDurationSeconds, language, audienceLevel, visualStyle);
  }

  public void assertDeletable() {
    if (status != ProjectStatus.DRAFT) {
      throw new ConflictException(
          "Only DRAFT projects can be deleted (current status: %s)".formatted(status));
    }
  }

  private void applyDetails(
      Topic topic,
      String title,
      VideoFormat videoFormat,
      int targetDurationSeconds,
      String language,
      AudienceLevel audienceLevel,
      VisualStyle visualStyle) {
    this.topic = topic;
    this.title = title;
    this.videoFormat = videoFormat;
    this.targetDurationSeconds = targetDurationSeconds;
    this.language = language;
    this.audienceLevel = audienceLevel;
    this.visualStyle = visualStyle;
  }

  /** Lazy; only call inside a transaction. */
  public Topic getTopic() {
    return topic;
  }

  public String getResearchSummary() {
    return researchSummary;
  }

  public List<String> getResearchOutline() {
    return List.copyOf(researchOutline);
  }

  public Instant getResearchCompletedAt() {
    return researchCompletedAt;
  }

  public Channel getChannel() {
    return channel;
  }

  /** Reads the FK without initialising the lazy proxy. */
  public UUID getChannelId() {
    return channel.getId();
  }

  public UUID getTopicId() {
    return topic == null ? null : topic.getId();
  }

  public String getTitle() {
    return title;
  }

  public VideoFormat getVideoFormat() {
    return videoFormat;
  }

  public int getTargetDurationSeconds() {
    return targetDurationSeconds;
  }

  public String getLanguage() {
    return language;
  }

  public AudienceLevel getAudienceLevel() {
    return audienceLevel;
  }

  public VisualStyle getVisualStyle() {
    return visualStyle;
  }

  public ProjectStatus getStatus() {
    return status;
  }
}
