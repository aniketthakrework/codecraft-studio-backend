package com.algocraft.codecraft.repository;

import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.enums.AssetType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetRepository extends JpaRepository<Asset, UUID> {

  List<Asset> findByProjectIdAndAssetType(UUID projectId, AssetType type);

  Optional<Asset> findBySceneIdAndAssetType(UUID sceneId, AssetType type);

  List<Asset> findBySceneIdIn(Collection<UUID> sceneIds);

  List<Asset> findBySceneIdAndAssetTypeOrderByPartIndexAsc(UUID sceneId, AssetType type);

  List<Asset> findByProjectIdAndAssetTypeOrderByPartIndexAsc(UUID projectId, AssetType type);
}
