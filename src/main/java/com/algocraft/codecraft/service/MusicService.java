package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.request.UpdateMusicRequest;
import com.algocraft.codecraft.dto.response.MusicResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.algocraft.codecraft.service.render.FfmpegLocator;
import com.algocraft.codecraft.service.render.FfmpegRunner;
import com.algocraft.codecraft.service.render.RenderCommands;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Background music for a project: one track, uploaded by the user with a note on its license,
 * mixed under the narration at render time.
 */
@Service
@Transactional(readOnly = true)
public class MusicService {

  public static final double DEFAULT_VOLUME = 0.15;
  private static final Map<String, String> TYPES =
      Map.of(
          "mp3", "audio/mpeg",
          "m4a", "audio/mp4",
          "aac", "audio/aac",
          "wav", "audio/wav",
          "ogg", "audio/ogg",
          "flac", "audio/flac");
  private static final Set<String> EXTENSIONS = TYPES.keySet();

  private final VideoProjectRepository projects;
  private final AssetRepository assets;
  private final WorkspaceStorage storage;
  private final FfmpegLocator ffmpeg;
  private final FfmpegRunner runner;

  public MusicService(
      VideoProjectRepository projects,
      AssetRepository assets,
      WorkspaceStorage storage,
      FfmpegLocator ffmpeg,
      FfmpegRunner runner) {
    this.projects = projects;
    this.assets = assets;
    this.storage = storage;
    this.ffmpeg = ffmpeg;
    this.runner = runner;
  }

  public Optional<MusicResponse> get(UUID projectId) {
    return current(projectId).map(MusicService::toResponse);
  }

  /** Replaces the project's music. The file is checked with FFmpeg (when installed) before it is kept. */
  @Transactional
  public MusicResponse upload(UUID projectId, MultipartFile file, String license, Double volume) {
    requireProject(projectId);
    if (file == null || file.isEmpty()) {
      throw new BadRequestException("Choose an audio file to upload");
    }
    String original = file.getOriginalFilename() == null ? "music" : Path.of(file.getOriginalFilename()).getFileName().toString();
    String ext = original.contains(".") ? original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
    if (!EXTENSIONS.contains(ext)) {
      throw new BadRequestException("Music must be one of: " + String.join(", ", EXTENSIONS.stream().sorted().toList()));
    }
    if (volume != null && (volume < 0 || volume > 1)) {
      throw new BadRequestException("Volume must be between 0 and 1");
    }

    Path scratch = storage.scratchDir(projectId, "upload-" + UUID.randomUUID().toString().substring(0, 8));
    try {
      Path temp = scratch.resolve("music." + ext);
      try {
        file.transferTo(temp);
      } catch (IOException e) {
        throw new UncheckedIOException("Cannot store the upload", e);
      }
      ffmpeg.ffmpeg().ifPresent(exe -> probe(exe, temp, scratch));

      String fileName = "music-" + UUID.randomUUID().toString().substring(0, 8) + "." + ext;
      String path = WorkspaceStorage.projectPath(projectId, "music", fileName);
      long size = storage.moveIn(temp, path);
      Asset asset = current(projectId).orElseGet(() -> new Asset(projectId, null, AssetType.MUSIC));
      Map<String, Object> meta = new HashMap<>();
      meta.put("originalName", original);
      meta.put("license", license == null || license.isBlank() ? null : license.strip());
      meta.put("volume", volume == null ? DEFAULT_VOLUME : volume);
      meta.values().removeIf(v -> v == null);
      String previous =
          asset.replaceFile(
              path, fileName, size, TYPES.get(ext), "upload", null, "upload:" + fileName, null, null, meta, java.util.List.of());
      assets.saveAndFlush(asset);
      if (previous != null) {
        storage.deleteAfterCommit(previous);
      }
      return toResponse(asset);
    } finally {
      storage.deleteTree(scratch);
    }
  }

  @Transactional
  public MusicResponse update(UUID projectId, UpdateMusicRequest request) {
    Asset asset = current(projectId).orElseThrow(() -> new ResourceNotFoundException("Music of project", projectId));
    Map<String, Object> changes = new HashMap<>();
    if (request.volume() != null) {
      changes.put("volume", request.volume());
    }
    if (request.license() != null) {
      changes.put("license", request.license().strip());
    }
    asset.updateMetadata(changes);
    return toResponse(assets.saveAndFlush(asset));
  }

  @Transactional
  public void delete(UUID projectId) {
    Asset asset = current(projectId).orElseThrow(() -> new ResourceNotFoundException("Music of project", projectId));
    storage.deleteAfterCommit(asset.getStoragePath());
    assets.delete(asset);
  }

  /** The track and level to mix at render time, when the project has music. */
  public Optional<Track> track(UUID projectId) {
    return current(projectId)
        .filter(a -> storage.exists(a.getStoragePath()))
        .map(a -> new Track(storage.resolve(a.getStoragePath()), a.getStoragePath(), volume(a)));
  }

  public record Track(Path file, String storagePath, double volume) {}

  private void probe(Path exe, Path file, Path workDir) {
    try {
      runner.run(exe, RenderCommands.probeAudio(file.getFileName().toString()), workDir, "probe", Duration.ofSeconds(30), () -> false);
    } catch (NonRetryableException e) {
      throw new BadRequestException("This file could not be read as audio");
    }
  }

  private Optional<Asset> current(UUID projectId) {
    return assets.findByProjectIdAndAssetType(projectId, AssetType.MUSIC).stream().findFirst();
  }

  private static double volume(Asset a) {
    return a.getGenerationMetadata().get("volume") instanceof Number n ? n.doubleValue() : DEFAULT_VOLUME;
  }

  private static MusicResponse toResponse(Asset a) {
    Map<String, Object> meta = a.getGenerationMetadata();
    return new MusicResponse(
        a.getId(),
        "/api/v1/assets/" + a.getId() + "/content",
        (String) meta.getOrDefault("originalName", a.getFileName()),
        (String) meta.get("license"),
        volume(a),
        a.getFileSize(),
        a.getUpdatedAt());
  }

  private void requireProject(UUID id) {
    if (!projects.existsById(id)) {
      throw new ResourceNotFoundException("Project", id);
    }
  }
}
