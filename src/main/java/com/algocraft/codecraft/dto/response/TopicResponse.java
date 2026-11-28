package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.Topic;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import com.algocraft.codecraft.model.enums.TopicSource;
import com.algocraft.codecraft.model.enums.TopicStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TopicResponse(
    UUID id,
    String title,
    String description,
    String rationale,
    List<String> keyPoints,
    TopicCategory category,
    AudienceLevel difficultyLevel,
    TopicStatus status,
    TopicSource source,
    UUID generationJobId,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  public static TopicResponse from(Topic t) {
    return new TopicResponse(
        t.getId(),
        t.getTitle(),
        t.getDescription(),
        t.getRationale(),
        t.getKeyPoints(),
        t.getCategory(),
        t.getDifficultyLevel(),
        t.getStatus(),
        t.getSource(),
        t.getGenerationJobId(),
        t.getVersion(),
        t.getCreatedAt(),
        t.getUpdatedAt());
  }
}
