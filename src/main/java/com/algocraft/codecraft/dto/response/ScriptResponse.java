package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.config.ScriptProperties;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.ScriptOrigin;
import com.algocraft.codecraft.model.enums.ScriptSectionKind;
import com.algocraft.codecraft.model.enums.ScriptStatus;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything the Script tab shows for a project.
 *
 * @param current the newest version, or null before the first script exists
 * @param versions every version, newest first
 * @param facts verified facts plus any fact the current version cites
 */
public record ScriptResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    UUID activeJobId,
    int wordsPerMinute,
    int targetWords,
    int targetSeconds,
    int verifiedFactCount,
    Version current,
    List<VersionSummary> versions,
    List<FactRef> facts) {

  public record Version(
      UUID id,
      int versionNumber,
      ScriptStatus status,
      ScriptOrigin origin,
      String title,
      List<Section> sections,
      int wordCount,
      int estimatedSeconds,
      Integer basedOnVersion,
      String changeNote,
      UUID generationJobId,
      Map<String, Object> generationMetadata,
      Instant approvedAt,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    public static Version from(Script s, ScriptProperties props) {
      return new Version(
          s.getId(),
          s.getVersionNumber(),
          s.getStatus(),
          s.getOrigin(),
          s.getTitle(),
          s.getSections().stream().map(sec -> Section.from(sec, props)).toList(),
          s.getWordCount(),
          props.estimateSeconds(s.getWordCount()),
          s.getBasedOnVersion(),
          s.getChangeNote(),
          s.getGenerationJobId(),
          s.getGenerationMetadata(),
          s.getApprovedAt(),
          s.getCreatedAt(),
          s.getUpdatedAt(),
          s.getVersion());
    }
  }

  public record Section(
      ScriptSectionKind kind,
      String heading,
      String narration,
      List<UUID> factIds,
      int wordCount,
      int estimatedSeconds) {

    static Section from(ScriptSection s, ScriptProperties props) {
      int words = s.wordCount();
      return new Section(
          s.kind(), s.heading(), s.narration(), s.factIds(), words, props.estimateSeconds(words));
    }
  }

  public record VersionSummary(
      int versionNumber,
      ScriptStatus status,
      ScriptOrigin origin,
      int wordCount,
      String changeNote,
      Instant createdAt) {

    public static VersionSummary from(Script s) {
      return new VersionSummary(
          s.getVersionNumber(),
          s.getStatus(),
          s.getOrigin(),
          s.getWordCount(),
          s.getChangeNote(),
          s.getCreatedAt());
    }
  }

  /**
   * @param usedInSections 0-based indexes of the current version's sections citing this fact
   */
  public record FactRef(
      UUID id,
      String claim,
      VerificationStatus verificationStatus,
      UUID sourceId,
      List<Integer> usedInSections) {}
}
