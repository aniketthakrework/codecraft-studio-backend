package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.request.GenerateVisualsRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.VisualsResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.VisualType;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.algocraft.codecraft.service.visual.Frame;
import com.algocraft.codecraft.service.visual.ImageGenerationProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scene visuals: which scenes need frames, generation requests and storing the PNGs. Frames are
 * "stale" when the scene's visual plan (type, description, code, title) changed afterwards.
 */
@Service
@Transactional(readOnly = true)
public class VisualService {

  private final VideoProjectRepository projects;
  private final SceneRepository scenes;
  private final ScriptRepository scripts;
  private final AssetRepository assets;
  private final ChannelRepository channels;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final WorkspaceStorage storage;
  private final ImageGenerationProvider images;

  public VisualService(
      VideoProjectRepository projects,
      SceneRepository scenes,
      ScriptRepository scripts,
      AssetRepository assets,
      ChannelRepository channels,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      WorkspaceStorage storage,
      ImageGenerationProvider images) {
    this.projects = projects;
    this.scenes = scenes;
    this.scripts = scripts;
    this.assets = assets;
    this.channels = channels;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.storage = storage;
    this.images = images;
  }

  // ---------------------------------------------------------------- API

  @Transactional
  public JobResponse request(UUID projectId, GenerateVisualsRequest request, String idempotencyKey) {
    if (idempotencyKey != null) {
      var existing = jobRepository.findByIdempotencyKey(idempotencyKey);
      if (existing.isPresent()) {
        return JobResponse.from(existing.get());
      }
    }
    requireProject(projectId);
    String blocked = blockedReason(projectId);
    if (blocked != null) {
      throw new ConflictException(blocked);
    }
    List<Scene> targets = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    if (request != null && request.sceneIds() != null) {
      Set<UUID> wanted = Set.copyOf(request.sceneIds());
      targets = targets.stream().filter(s -> wanted.contains(s.getId())).toList();
      if (targets.size() != wanted.size()) {
        throw new BadRequestException("Some scenes do not belong to this project");
      }
    }
    if (request == null || !request.force()) {
      Map<UUID, List<Asset>> frames = framesByScene(projectId);
      targets = targets.stream().filter(s -> !upToDate(frames.get(s.getId()), s)).toList();
      if (targets.isEmpty()) {
        throw new ConflictException(
            "Every selected scene already has up-to-date visuals; use force to regenerate");
      }
    }
    Map<String, Object> payload = new HashMap<>();
    payload.put("sceneIds", targets.stream().map(s -> s.getId().toString()).toList());
    return jobs.enqueue(JobType.VISUAL_GENERATION, projectId, payload, idempotencyKey);
  }

  public VisualsResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    Map<UUID, List<Asset>> frames = framesByScene(projectId);
    int ready = 0;
    int stale = 0;
    int placeholders = 0;
    List<VisualsResponse.SceneVisual> views = new ArrayList<>();
    for (Scene s : list) {
      List<Asset> parts = frames.getOrDefault(s.getId(), List.of());
      String kind = null;
      boolean placeholder = false;
      boolean isStale = false;
      if (!parts.isEmpty()) {
        Map<String, Object> meta = parts.getFirst().getGenerationMetadata();
        kind = (String) meta.get("kind");
        placeholder = Boolean.TRUE.equals(meta.get("placeholder"));
        isStale = !parts.getFirst().getSourceHash().equals(fingerprint(s));
        if (isStale) {
          stale++;
        } else {
          ready++;
        }
        if (placeholder) {
          placeholders++;
        }
      }
      views.add(
          new VisualsResponse.SceneVisual(
              s.getId(),
              s.getSequenceNumber(),
              s.getTitle(),
              s.getVisualType(),
              s.getVisualPrompt(),
              kind,
              placeholder,
              isStale,
              parts.isEmpty() ? null : parts.getFirst().getUpdatedAt(),
              parts.stream()
                  .map(
                      a ->
                          new VisualsResponse.FrameView(
                              a.getId(),
                              "/api/v1/assets/" + a.getId() + "/content",
                              a.getPartIndex(),
                              a.getGenerationMetadata().get("atFraction") instanceof Number n
                                  ? n.doubleValue()
                                  : 0,
                              (String) a.getGenerationMetadata().get("caption")))
                  .toList()));
    }
    return new VisualsResponse(
        projectId,
        project.getStatus(),
        activeJob(projectId).map(WorkflowJob::getId).orElse(null),
        images.name(),
        images.isFree(),
        blockedReason(projectId),
        new VisualsResponse.Counts(list.size(), ready, stale, list.size() - ready - stale, placeholders),
        views);
  }

  // ---------------------------------------------------------------- used by VisualJobHandler

  /** What to draw for one scene, or empty when the scene is gone or this job already drew it. */
  public Optional<SceneInput> beginScene(UUID projectId, UUID sceneId, UUID jobId) {
    Optional<Scene> found = scenes.findByIdAndProjectId(sceneId, projectId);
    if (found.isEmpty()) {
      return Optional.empty();
    }
    List<Asset> existing =
        assets.findBySceneIdAndAssetTypeOrderByPartIndexAsc(sceneId, AssetType.VISUAL_FRAME);
    if (!existing.isEmpty() && jobId.equals(existing.getFirst().getGenerationJobId())) {
      return Optional.empty();
    }
    Scene scene = found.get();
    VideoProject project = requireProject(projectId);
    return Optional.of(
        new SceneInput(
            scene.getId(),
            scene.getSequenceNumber(),
            scene.getTitle(),
            scene.getNarration(),
            scene.getVisualType(),
            scene.getVisualPrompt(),
            scene.getCodeSnippet(),
            scene.getCodeLanguage(),
            project.getTitle(),
            project.getAudienceLevel().name(),
            channels.findById(project.getChannelId()).map(Channel::getName).orElse(""),
            fingerprint(scene)));
  }

  /**
   * Stores the frames of one scene, replacing its previous frames (old files are deleted after
   * commit). {@code metadata} is stored with the first frame.
   */
  @Transactional
  public void saveFrames(
      UUID projectId,
      UUID jobId,
      SceneInput input,
      String kind,
      boolean placeholder,
      String provider,
      List<Frame> frames,
      Map<String, Object> metadata) {
    if (scenes.findByIdAndProjectId(input.sceneId(), projectId).isEmpty()) {
      return; // deleted while drawing
    }
    List<Asset> existing =
        assets.findBySceneIdAndAssetTypeOrderByPartIndexAsc(input.sceneId(), AssetType.VISUAL_FRAME);
    String batch = UUID.randomUUID().toString().substring(0, 6);
    for (int i = 0; i < frames.size(); i++) {
      Frame frame = frames.get(i);
      String fileName =
          "scene-%s-%s-%d.png".formatted(input.sceneId().toString().substring(0, 8), batch, i);
      String path = WorkspaceStorage.projectPath(projectId, "images", fileName);
      long size = storage.write(path, frame.png());
      int part = i;
      Asset asset =
          existing.stream()
              .filter(a -> a.getPartIndex() == part)
              .findFirst()
              .orElseGet(() -> new Asset(projectId, input.sceneId(), AssetType.VISUAL_FRAME, part));
      Map<String, Object> meta = new LinkedHashMap<>();
      if (i == 0) {
        meta.putAll(metadata);
      }
      meta.put("kind", kind);
      meta.put("placeholder", placeholder);
      meta.put("atFraction", frame.atFraction());
      if (frame.caption() != null) {
        meta.put("caption", frame.caption());
      }
      if (frame.svg() != null) {
        meta.put("svg", frame.svg());
      }
      String previous =
          asset.replaceFile(
              path,
              fileName,
              size,
              "image/png",
              provider,
              null,
              input.fingerprint(),
              null,
              jobId,
              meta,
              List.of());
      assets.save(asset);
      if (previous != null) {
        storage.deleteAfterCommit(previous);
      }
    }
    // An animation with fewer frames than before: drop the extra parts.
    for (Asset old : existing) {
      if (old.getPartIndex() >= frames.size()) {
        storage.deleteAfterCommit(old.getStoragePath());
        assets.delete(old);
      }
    }
    assets.flush();
  }

  // ---------------------------------------------------------------- types & helpers

  public record SceneInput(
      UUID sceneId,
      int sequenceNumber,
      String title,
      String narration,
      VisualType visualType,
      String visualPrompt,
      String codeSnippet,
      String codeLanguage,
      String projectTitle,
      String audience,
      String channelName,
      String fingerprint) {}

  private String blockedReason(UUID projectId) {
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    if (list.isEmpty()) {
      return "Plan the scenes before generating visuals";
    }
    Optional<Script> script = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId);
    if (script.isEmpty() || !list.getFirst().getScriptId().equals(script.get().getId())) {
      return "The scenes are out of date with the script; re-plan them before generating visuals";
    }
    if (activeJob(projectId).isPresent()) {
      return "Visuals are already being generated for this project";
    }
    return null;
  }

  private boolean upToDate(List<Asset> frames, Scene scene) {
    return frames != null
        && !frames.isEmpty()
        && frames.getFirst().getSourceHash().equals(fingerprint(scene))
        && frames.stream().allMatch(a -> storage.exists(a.getStoragePath()));
  }

  /** Everything that decides what is drawn; the image provider matters only for illustrations. */
  String fingerprint(Scene s) {
    String source =
        String.join(
            "|",
            s.getVisualType().name(),
            s.getTitle(),
            s.getVisualPrompt(),
            s.getCodeSnippet() == null ? "" : s.getCodeSnippet(),
            s.getCodeLanguage() == null ? "" : s.getCodeLanguage(),
            s.getVisualType() == VisualType.IMAGE ? images.name() : "");
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private Map<UUID, List<Asset>> framesByScene(UUID projectId) {
    return assets.findByProjectIdAndAssetTypeOrderByPartIndexAsc(projectId, AssetType.VISUAL_FRAME).stream()
        .collect(Collectors.groupingBy(Asset::getSceneId));
  }

  private Optional<WorkflowJob> activeJob(UUID projectId) {
    return jobRepository.findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
        projectId, JobType.VISUAL_GENERATION, EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }
}
