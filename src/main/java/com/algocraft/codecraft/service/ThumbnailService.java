package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.request.ThumbnailRequest;
import com.algocraft.codecraft.dto.response.ThumbnailResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.algocraft.codecraft.service.visual.CardRenderer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The YouTube thumbnail: a headline over a featured scene frame, drawn locally in well under a
 * second, so it is made in the request rather than as a job.
 */
@Service
@Transactional(readOnly = true)
public class ThumbnailService {

  /** Frames that make good thumbnails come first; placeholders last. */
  private static final Map<String, Integer> KIND_RANK =
      Map.of("AI_DIAGRAM", 0, "AI_ANIMATION", 1, "AI_IMAGE", 2, "CODE_CARD", 3, "PLACEHOLDER", 9);

  private final VideoProjectRepository projects;
  private final SceneRepository scenes;
  private final AssetRepository assets;
  private final ChannelRepository channels;
  private final WorkspaceStorage storage;
  private final CardRenderer cards;

  public ThumbnailService(
      VideoProjectRepository projects,
      SceneRepository scenes,
      AssetRepository assets,
      ChannelRepository channels,
      WorkspaceStorage storage,
      CardRenderer cards) {
    this.projects = projects;
    this.scenes = scenes;
    this.assets = assets;
    this.channels = channels;
    this.storage = storage;
    this.cards = cards;
  }

  public ThumbnailResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    ThumbnailResponse.Thumbnail current =
        thumbnail(projectId)
            .filter(a -> storage.exists(a.getStoragePath()))
            .map(
                a ->
                    new ThumbnailResponse.Thumbnail(
                        a.getId(),
                        "/api/v1/assets/" + a.getId() + "/content",
                        (String) a.getGenerationMetadata().get("text"),
                        a.getGenerationMetadata().get("frameAssetId") instanceof String s ? UUID.fromString(s) : null,
                        a.getUpdatedAt()))
            .orElse(null);
    return new ThumbnailResponse(current, project.getTitle(), candidates(projectId));
  }

  @Transactional
  public ThumbnailResponse create(UUID projectId, ThumbnailRequest request) {
    VideoProject project = requireProject(projectId);
    List<ThumbnailResponse.Candidate> candidates = candidates(projectId);
    UUID frameId =
        request.frameAssetId() != null
            ? request.frameAssetId()
            : candidates.stream().findFirst().map(ThumbnailResponse.Candidate::frameAssetId).orElse(null);
    byte[] background = null;
    if (frameId != null) {
      Asset frame =
          assets
              .findById(frameId)
              .filter(a -> a.getProjectId().equals(projectId) && a.getAssetType() == AssetType.VISUAL_FRAME)
              .orElseThrow(() -> new BadRequestException("That frame does not belong to this project"));
      try {
        background = Files.readAllBytes(storage.resolve(frame.getStoragePath()));
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    String channel = channels.findById(project.getChannelId()).map(Channel::getName).orElse("");
    byte[] png = cards.thumbnail(request.text().strip(), channel, background);

    String fileName = "thumbnail-" + UUID.randomUUID().toString().substring(0, 8) + ".png";
    String path = WorkspaceStorage.projectPath(projectId, "thumbnail", fileName);
    long size = storage.write(path, png);
    Asset asset = thumbnail(projectId).orElseGet(() -> new Asset(projectId, null, AssetType.THUMBNAIL));
    Map<String, Object> meta = new java.util.HashMap<>();
    meta.put("text", request.text().strip());
    if (frameId != null) {
      meta.put("frameAssetId", frameId.toString());
    }
    String previous =
        asset.replaceFile(path, fileName, size, "image/png", "local", null, "thumbnail:" + fileName, null, null, meta, List.of());
    assets.saveAndFlush(asset);
    if (previous != null) {
      storage.deleteAfterCommit(previous);
    }
    return get(projectId);
  }

  private List<ThumbnailResponse.Candidate> candidates(UUID projectId) {
    Map<UUID, Scene> byId =
        scenes.findByProjectIdOrderBySequenceNumberAsc(projectId).stream()
            .collect(Collectors.toMap(Scene::getId, Function.identity()));
    return assets.findByProjectIdAndAssetTypeOrderByPartIndexAsc(projectId, AssetType.VISUAL_FRAME).stream()
        .filter(a -> byId.containsKey(a.getSceneId()))
        .map(
            a -> {
              Scene s = byId.get(a.getSceneId());
              return new ThumbnailResponse.Candidate(
                  a.getId(),
                  "/api/v1/assets/" + a.getId() + "/content",
                  s.getSequenceNumber(),
                  s.getTitle(),
                  (String) a.getGenerationMetadata().get("kind"));
            })
        .sorted(
            Comparator.comparingInt((ThumbnailResponse.Candidate c) -> KIND_RANK.getOrDefault(c.kind(), 5))
                .thenComparingInt(ThumbnailResponse.Candidate::sceneSequence))
        .toList();
  }

  private Optional<Asset> thumbnail(UUID projectId) {
    return assets.findByProjectIdAndAssetType(projectId, AssetType.THUMBNAIL).stream().findFirst();
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }
}
