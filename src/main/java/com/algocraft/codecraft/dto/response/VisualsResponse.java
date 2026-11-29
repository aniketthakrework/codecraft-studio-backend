package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VisualType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Everything the Visuals tab shows for a project.
 *
 * @param imageProvider active illustration provider ({@code fake} draws abstract placeholder art)
 * @param blockedReason why visuals cannot be generated right now, or null
 */
public record VisualsResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    UUID activeJobId,
    String imageProvider,
    boolean imageProviderFree,
    String blockedReason,
    Counts counts,
    List<SceneVisual> scenes) {

  /**
   * @param placeholders scenes shown with a title card (presenter, stock clip, missing code)
   */
  public record Counts(int scenes, int ready, int stale, int missing, int placeholders) {}

  /**
   * @param kind how the visual was made: CODE_CARD, AI_DIAGRAM, AI_ANIMATION, AI_IMAGE or
   *     PLACEHOLDER; null without frames
   * @param stale the scene's visual plan changed after these frames were made
   */
  public record SceneVisual(
      UUID sceneId,
      int sequenceNumber,
      String title,
      VisualType visualType,
      String visualPrompt,
      String kind,
      boolean placeholder,
      boolean stale,
      Instant generatedAt,
      List<FrameView> frames) {}

  public record FrameView(UUID assetId, String url, int partIndex, double atFraction, String caption) {}
}
