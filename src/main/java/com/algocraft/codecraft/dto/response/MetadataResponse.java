package com.algocraft.codecraft.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * YouTube metadata as shown on the Publish tab.
 *
 * @param metadata the stored metadata, or null before the first generation
 * @param chapters chapters from the scene timings (empty when YouTube's rules cannot be met)
 * @param fullDescription what to paste into YouTube: body, chapters, sources and hashtags
 * @param warnings problems YouTube would reject or that are worth fixing
 */
public record MetadataResponse(
    UUID projectId,
    UUID activeJobId,
    Metadata metadata,
    List<Chapter> chapters,
    List<Source> sources,
    String fullDescription,
    List<String> warnings) {

  public record Metadata(
      String title,
      List<String> titleOptions,
      String description,
      List<String> tags,
      List<String> hashtags,
      boolean includeChapters,
      boolean includeSources,
      boolean edited,
      Instant updatedAt,
      long version) {}

  /**
   * @param time YouTube timestamp, e.g. {@code 1:05}
   */
  public record Chapter(String time, long startMs, String title) {}

  public record Source(String title, String url) {}
}
