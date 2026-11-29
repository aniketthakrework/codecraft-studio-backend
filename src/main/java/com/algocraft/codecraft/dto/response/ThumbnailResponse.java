package com.algocraft.codecraft.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The project's thumbnail and what it can be made from.
 *
 * @param thumbnail the current thumbnail, or null
 * @param defaultText suggested headline when none was chosen yet
 * @param candidates scene frames that can be featured, best first
 */
public record ThumbnailResponse(
    Thumbnail thumbnail, String defaultText, List<Candidate> candidates) {

  public record Thumbnail(
      UUID assetId, String url, String text, UUID frameAssetId, Instant updatedAt) {}

  public record Candidate(
      UUID frameAssetId, String url, int sceneSequence, String sceneTitle, String kind) {}
}
