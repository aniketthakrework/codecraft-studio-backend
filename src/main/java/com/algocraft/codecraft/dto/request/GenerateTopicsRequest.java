package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Leave {@code category} / {@code audienceLevel} empty for a mix. {@code focus} narrows the ideas,
 * e.g. "Java collections internals".
 */
public record GenerateTopicsRequest(
    TopicCategory category,
    AudienceLevel audienceLevel,
    @Min(1) @Max(10) Integer count,
    @Size(max = 300) String focus) {

  public static final int DEFAULT_COUNT = 6;

  public int countOrDefault() {
    return count == null ? DEFAULT_COUNT : count;
  }
}
