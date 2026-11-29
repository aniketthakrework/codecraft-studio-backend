package com.algocraft.codecraft.model;

import com.algocraft.codecraft.model.enums.AssetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A generated media file in the workspace. A scene has at most one current asset per type;
 * regenerating replaces the file and updates this row in place.
 */
@Entity
@Table(name = "assets")
public class Asset extends BaseEntity {

  @Column(name = "project_id", nullable = false)
  private UUID projectId;

  @Column(name = "scene_id")
  private UUID sceneId;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset_type", nullable = false, length = 30)
  private AssetType assetType;

  /** Position among several files of the same type for one scene (animation frames); 0 otherwise. */
  @Column(name = "part_index", nullable = false)
  private int partIndex;

  /** Path relative to the workspace root, with forward slashes. */
  @Column(name = "storage_path", nullable = false, length = 500)
  private String storagePath;

  @Column(name = "file_name", nullable = false, length = 200)
  private String fileName;

  @Column(name = "file_size", nullable = false)
  private long fileSize;

  @Column(name = "mime_type", nullable = false, length = 100)
  private String mimeType;

  @Column(nullable = false, length = 30)
  private String provider;

  @Column(name = "duration_ms")
  private Long durationMs;

  /** Fingerprint of the inputs (narration, voice, settings) the file was made from. */
  @Column(name = "source_hash", nullable = false, length = 64)
  private String sourceHash;

  @Column(name = "voice_profile_id")
  private UUID voiceProfileId;

  @Column(name = "generation_job_id")
  private UUID generationJobId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "generation_metadata", nullable = false, columnDefinition = "jsonb")
  private Map<String, Object> generationMetadata = new HashMap<>();

  /** Word timings for narration (subtitles). */
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private List<WordTiming> timings = new ArrayList<>();

  protected Asset() {}

  public Asset(UUID projectId, UUID sceneId, AssetType assetType) {
    this(projectId, sceneId, assetType, 0);
  }

  public Asset(UUID projectId, UUID sceneId, AssetType assetType, int partIndex) {
    this.projectId = projectId;
    this.sceneId = sceneId;
    this.assetType = assetType;
    this.partIndex = partIndex;
  }

  /** Points the asset at a newly generated file. Returns the previous path (to delete), if any. */
  public String replaceFile(
      String storagePath,
      String fileName,
      long fileSize,
      String mimeType,
      String provider,
      Long durationMs,
      String sourceHash,
      UUID voiceProfileId,
      UUID generationJobId,
      Map<String, Object> metadata,
      List<WordTiming> timings) {
    String previous = this.storagePath;
    this.storagePath = storagePath;
    this.fileName = fileName;
    this.fileSize = fileSize;
    this.mimeType = mimeType;
    this.provider = provider;
    this.durationMs = durationMs;
    this.sourceHash = sourceHash;
    this.voiceProfileId = voiceProfileId;
    this.generationJobId = generationJobId;
    this.generationMetadata = metadata == null ? new HashMap<>() : new HashMap<>(metadata);
    this.timings = timings == null ? new ArrayList<>() : new ArrayList<>(timings);
    return previous;
  }

  /** Changes settings stored with the file (e.g. music volume) without replacing it. */
  public void updateMetadata(Map<String, Object> changes) {
    Map<String, Object> merged = new HashMap<>(generationMetadata);
    merged.putAll(changes);
    this.generationMetadata = merged;
  }

  public UUID getProjectId() {
    return projectId;
  }

  public UUID getSceneId() {
    return sceneId;
  }

  public AssetType getAssetType() {
    return assetType;
  }

  public int getPartIndex() {
    return partIndex;
  }

  public String getStoragePath() {
    return storagePath;
  }

  public String getFileName() {
    return fileName;
  }

  public long getFileSize() {
    return fileSize;
  }

  public String getMimeType() {
    return mimeType;
  }

  public String getProvider() {
    return provider;
  }

  public Long getDurationMs() {
    return durationMs;
  }

  public String getSourceHash() {
    return sourceHash;
  }

  public UUID getVoiceProfileId() {
    return voiceProfileId;
  }

  public UUID getGenerationJobId() {
    return generationJobId;
  }

  public Map<String, Object> getGenerationMetadata() {
    return Map.copyOf(generationMetadata);
  }

  public List<WordTiming> getTimings() {
    return List.copyOf(timings);
  }
}
