package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** A topic idea added by hand. */
public record CreateTopicRequest(
    @NotBlank @Size(max = 255) String title,
    @Size(max = 500) String description,
    @Size(max = 2000) String rationale,
    @Size(max = 8) List<@NotBlank @Size(max = 300) String> keyPoints,
    @NotNull TopicCategory category,
    @NotNull AudienceLevel difficultyLevel) {}
