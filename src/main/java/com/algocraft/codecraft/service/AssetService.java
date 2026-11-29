package com.algocraft.codecraft.service;

import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Generated media files: serving them and cleaning them up when their scenes go away. */
@Service
@Transactional(readOnly = true)
public class AssetService {

  private final AssetRepository assets;
  private final WorkspaceStorage storage;

  public AssetService(AssetRepository assets, WorkspaceStorage storage) {
    this.assets = assets;
    this.storage = storage;
  }

  /** The file behind an asset, for streaming. */
  public StoredFile content(UUID assetId) {
    Asset asset =
        assets.findById(assetId).orElseThrow(() -> new ResourceNotFoundException("Asset", assetId));
    if (!storage.exists(asset.getStoragePath())) {
      throw new ResourceNotFoundException("File of asset", assetId);
    }
    return new StoredFile(storage.resolve(asset.getStoragePath()), asset.getMimeType(), asset.getFileName());
  }

  /**
   * Removes the assets of scenes about to be deleted, and their files after commit. Call it before
   * deleting the scenes (the database would cascade the rows but cannot delete files).
   */
  @Transactional
  public void deleteForScenes(Collection<UUID> sceneIds) {
    if (sceneIds.isEmpty()) {
      return;
    }
    var list = assets.findBySceneIdIn(sceneIds);
    list.forEach(a -> storage.deleteAfterCommit(a.getStoragePath()));
    assets.deleteAll(list);
    assets.flush();
  }

  /** Subtitles as WebVTT, which browsers can show on a video element (they cannot read SRT). */
  public String webVtt(UUID assetId) {
    Asset asset =
        assets.findById(assetId).orElseThrow(() -> new ResourceNotFoundException("Asset", assetId));
    if (asset.getAssetType() != AssetType.SUBTITLES) {
      throw new BadRequestException("Only subtitles can be converted to WebVTT");
    }
    try {
      String srt = Files.readString(storage.resolve(asset.getStoragePath()), StandardCharsets.UTF_8);
      return "WEBVTT\n\n" + srt.replaceAll("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})", "$1.$2");
    } catch (IOException e) {
      throw new ResourceNotFoundException("File of asset", assetId);
    }
  }

  public record StoredFile(Path path, String mimeType, String fileName) {}
}
