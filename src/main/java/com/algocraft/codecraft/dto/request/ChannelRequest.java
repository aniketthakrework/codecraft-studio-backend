package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Create/update payload. {@code version} is ignored on create; on update, when supplied, it must
 * match the stored version (optimistic locking).
 */
public record ChannelRequest(
    @NotBlank @Size(max = 150) String name,
    @Size(max = 500) @Pattern(regexp = "^https?://.+", message = "must be an http(s) URL")
        String channelUrl,
    @Size(max = 100) String youtubeChannelId,
    @Size(max = 5000) String description,
    @NotBlank
        @Pattern(
            regexp = "^[a-z]{2}(-[A-Z]{2})?$",
            message = "must be a language code such as 'en' or 'en-US'")
        String defaultLanguage,
    Long version) {}
