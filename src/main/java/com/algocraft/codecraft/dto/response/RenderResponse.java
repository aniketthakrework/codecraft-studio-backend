package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.enums.ProjectStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The Render tab: what must be ready before rendering, and the current video.
 *
 * @param checklist every requirement, in order; rendering is possible when all are ok
 * @param blockedReason the first unmet requirement, or null
 * @param music background track mixed under the narration, or null
 * @param video the latest render, or null
 */
public record RenderResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    UUID activeJobId,
    boolean ready,
    String blockedReason,
    List<Check> checklist,
    Settings settings,
    MusicResponse music,
    Video video) {

  public record Check(String key, String label, boolean ok, String detail) {}

  public record Settings(
      int width, int height, int fps, boolean subtitleTrack, double sceneFadeSeconds) {}

  /**
   * @param stale narration or visuals changed after this render
   */
  public record Video(
      UUID assetId,
      String url,
      String subtitlesUrl,
      String subtitlesVttUrl,
      long fileSize,
      long durationMs,
      int scenes,
      boolean stale,
      Instant renderedAt) {}
}
