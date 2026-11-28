package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Optional fields fall back to sensible defaults: LONG_FORM, configured duration, the channel's
 * language, INTERMEDIATE audience and MIXED visuals.
 */
public record CreateProjectRequest(
    @NotNull UUID channelId,
    UUID topicId,
    @NotBlank @Size(max = 255) String title,
    VideoFormat videoFormat,
    @Positive @Max(7200) Integer targetDurationSeconds,
    @Pattern(
            regexp = "^[a-z]{2}(-[A-Z]{2})?$",
            message = "must be a language code such as 'en' or 'en-US'")
        String language,
    AudienceLevel audienceLevel,
    VisualStyle visualStyle) {}
