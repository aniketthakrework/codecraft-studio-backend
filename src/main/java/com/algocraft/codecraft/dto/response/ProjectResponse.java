package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(
    UUID id,
    UUID channelId,
    UUID topicId,
    String title,
    VideoFormat videoFormat,
    int targetDurationSeconds,
    String language,
    AudienceLevel audienceLevel,
    VisualStyle visualStyle,
    ProjectStatus status,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  public static ProjectResponse from(VideoProject p) {
    return new ProjectResponse(
        p.getId(),
        p.getChannelId(),
        p.getTopicId(),
        p.getTitle(),
        p.getVideoFormat(),
        p.getTargetDurationSeconds(),
        p.getLanguage(),
        p.getAudienceLevel(),
        p.getVisualStyle(),
        p.getStatus(),
        p.getVersion(),
        p.getCreatedAt(),
        p.getUpdatedAt());
  }
}
