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
 * Full replacement of editable project details. Channel and status are not editable here; {@code
 * version} is required so concurrent edits are detected.
 */
public record UpdateProjectRequest(
    UUID topicId,
    @NotBlank @Size(max = 255) String title,
    @NotNull VideoFormat videoFormat,
    @NotNull @Positive @Max(7200) Integer targetDurationSeconds,
    @NotBlank
        @Pattern(
            regexp = "^[a-z]{2}(-[A-Z]{2})?$",
            message = "must be a language code such as 'en' or 'en-US'")
        String language,
    @NotNull AudienceLevel audienceLevel,
    @NotNull VisualStyle visualStyle,
    @NotNull Long version) {}
