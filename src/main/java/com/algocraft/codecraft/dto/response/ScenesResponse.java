package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.SceneStatus;
import com.algocraft.codecraft.model.enums.VisualType;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Everything the Scenes tab shows for a project.
 *
 * @param scriptVersion newest script version, or null when there is no script
 * @param scriptApproved whether that version is approved (required to plan scenes)
 * @param scenesFromVersion script version the scenes were planned from, or null without scenes
 * @param stale the script has a newer version than the one the scenes came from
 * @param blockedReason why scenes cannot be (re)planned right now, or null
 */
public record ScenesResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    UUID activeJobId,
    Integer scriptVersion,
    boolean scriptApproved,
    int scriptWordCount,
    Integer scenesFromVersion,
    boolean stale,
    String blockedReason,
    int targetSeconds,
    int totalSeconds,
    int sceneWordCount,
    List<SceneView> scenes) {

  /** Scenes longer than this are hard to keep visually interesting. */
  static final int LONG_SCENE_SECONDS = 75;

  public record SceneView(
      UUID id,
      int sequenceNumber,
      Integer sectionIndex,
      String title,
      String narration,
      int wordCount,
      int durationSeconds,
      VisualType visualType,
      String visualPrompt,
      String codeSnippet,
      String codeLanguage,
      List<String> requiredAssets,
      SceneStatus status,
      boolean edited,
      List<String> warnings,
      long version) {

    public static SceneView from(Scene s) {
      List<String> warnings = new ArrayList<>();
      if (s.getVisualType() == VisualType.CODE_DEMO && s.getCodeSnippet() == null) {
        warnings.add("Code demo without a code snippet");
      }
      if (s.getVisualType() != VisualType.CODE_DEMO && s.getCodeSnippet() != null) {
        warnings.add("Has a code snippet but is not a code demo");
      }
      if (s.getDurationSeconds() > LONG_SCENE_SECONDS) {
        warnings.add("Over %d seconds — consider splitting it".formatted(LONG_SCENE_SECONDS));
      }
      return new SceneView(
          s.getId(),
          s.getSequenceNumber(),
          s.getSectionIndex(),
          s.getTitle(),
          s.getNarration(),
          s.wordCount(),
          s.getDurationSeconds(),
          s.getVisualType(),
          s.getVisualPrompt(),
          s.getCodeSnippet(),
          s.getCodeLanguage(),
          s.getRequiredAssets(),
          s.getStatus(),
          s.isEdited(),
          List.copyOf(warnings),
          s.getVersion());
    }
  }
}
