package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Make the thumbnail.
 *
 * @param text headline, a few words (YouTube thumbnails are read at a glance)
 * @param frameAssetId scene frame to feature; null = the best available frame
 */
public record ThumbnailRequest(@NotBlank @Size(max = 80) String text, UUID frameAssetId) {}
