package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.enums.ProjectStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Everything the Narration tab shows for a project.
 *
 * @param provider active voice provider ({@code fake} produces placeholder tones)
 * @param blockedReason why narration cannot be generated right now, or null
 */
public record NarrationResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    UUID activeJobId,
    String provider,
    String model,
    boolean providerFree,
    String blockedReason,
    List<VoiceProfileResponse> profiles,
    Counts counts,
    long totalDurationMs,
    int estimatedSeconds,
    List<SceneAudio> scenes) {

  /**
   * @param missing scenes without audio
   * @param stale scenes whose narration or voice changed after the audio was made
   */
  public record Counts(int scenes, int ready, int stale, int missing) {}

  public record SceneAudio(
      UUID sceneId,
      int sequenceNumber,
      String title,
      int wordCount,
      int estimatedSeconds,
      Audio audio) {}

  /**
   * @param url where the audio file can be streamed from
   * @param stale the scene's narration or voice settings changed since this file was made
   */
  public record Audio(
      UUID assetId,
      String url,
      String mimeType,
      long fileSize,
      Long durationMs,
      String provider,
      UUID voiceProfileId,
      String voiceProfileName,
      boolean stale,
      Instant createdAt) {}
}
