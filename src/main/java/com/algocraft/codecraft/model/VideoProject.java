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
import java.util.UUID;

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

  protected VideoProject() {}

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
