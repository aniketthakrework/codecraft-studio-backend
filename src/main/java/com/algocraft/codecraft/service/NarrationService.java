package com.algocraft.codecraft.service;

import com.algocraft.codecraft.config.ScriptProperties;
import com.algocraft.codecraft.dto.request.GenerateNarrationRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.NarrationResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.VoiceProfile;
import com.algocraft.codecraft.model.VoiceSettings;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.VoiceProfileRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.algocraft.codecraft.service.voice.SpeechResult;
import com.algocraft.codecraft.service.voice.VoiceGenerationProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scene narration: which scenes need audio, generation requests, and storing the files. Audio is
 * "stale" when the scene's narration or the voice settings changed after it was generated.
 */
@Service
@Transactional(readOnly = true)
public class NarrationService {

  static final String OPERATION = "voice.narration";

  private final VideoProjectRepository projects;
  private final SceneRepository scenes;
  private final ScriptRepository scripts;
  private final AssetRepository assets;
  private final VoiceProfileRepository profileRepository;
  private final VoiceProfileService profiles;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final VoiceGenerationProvider provider;
  private final WorkspaceStorage storage;
  private final ScriptProperties scriptProperties;

  public NarrationService(
      VideoProjectRepository projects,
      SceneRepository scenes,
      ScriptRepository scripts,
      AssetRepository assets,
      VoiceProfileRepository profileRepository,
      VoiceProfileService profiles,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      VoiceGenerationProvider provider,
      WorkspaceStorage storage,
      ScriptProperties scriptProperties) {
    this.projects = projects;
    this.scenes = scenes;
    this.scripts = scripts;
    this.assets = assets;
    this.profileRepository = profileRepository;
    this.profiles = profiles;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.provider = provider;
    this.storage = storage;
    this.scriptProperties = scriptProperties;
  }

  // ---------------------------------------------------------------- API

  /**
   * Queues narration for the requested scenes (all by default). Without {@code force}, scenes whose
   * audio is up to date are left alone.
   */
  @Transactional
  public JobResponse request(UUID projectId, GenerateNarrationRequest request, String idempotencyKey) {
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
    VoiceProfile profile = profiles.resolve(request == null ? null : request.voiceProfileId());
    List<Scene> all = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    List<Scene> targets = all;
    if (request != null && request.sceneIds() != null) {
      Set<UUID> wanted = Set.copyOf(request.sceneIds());
      targets = all.stream().filter(s -> wanted.contains(s.getId())).toList();
      if (targets.size() != wanted.size()) {
        throw new BadRequestException("Some scenes do not belong to this project");
      }
    }
    boolean force = request != null && request.force();
    if (!force) {
      Map<UUID, Asset> audio = audioByScene(projectId);
      targets =
          targets.stream()
              .filter(s -> !upToDate(audio.get(s.getId()), s, profile))
              .toList();
      if (targets.isEmpty()) {
        throw new ConflictException(
            "Every selected scene already has up-to-date narration; use force to regenerate");
      }
    }
    Map<String, Object> payload = new HashMap<>();
    payload.put("voiceProfileId", profile.getId().toString());
    payload.put("sceneIds", targets.stream().map(s -> s.getId().toString()).toList());
    return jobs.enqueue(JobType.NARRATION_GENERATION, projectId, payload, idempotencyKey);
  }

  public NarrationResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    Map<UUID, Asset> audio = audioByScene(projectId);
    Map<UUID, VoiceProfile> profileById =
        profileRepository.findAll().stream()
            .collect(Collectors.toMap(VoiceProfile::getId, Function.identity()));
    VoiceProfile fallback = profileRepository.findFirstByDefaultProfileTrue().orElse(null);

    int ready = 0;
    int stale = 0;
    long totalMs = 0;
    List<NarrationResponse.SceneAudio> sceneViews = new ArrayList<>();
    for (Scene s : list) {
      Asset a = audio.get(s.getId());
      NarrationResponse.Audio view = null;
      if (a != null) {
        VoiceProfile used =
            a.getVoiceProfileId() == null ? fallback : profileById.getOrDefault(a.getVoiceProfileId(), fallback);
        boolean isStale = used == null || !a.getSourceHash().equals(fingerprint(s, used));
        if (isStale) {
          stale++;
        } else {
          ready++;
        }
        totalMs += a.getDurationMs() == null ? 0 : a.getDurationMs();
        view =
            new NarrationResponse.Audio(
                a.getId(),
                "/api/v1/assets/" + a.getId() + "/content",
                a.getMimeType(),
                a.getFileSize(),
                a.getDurationMs(),
                a.getProvider(),
                a.getVoiceProfileId(),
                used == null ? null : used.getName(),
                isStale,
                a.getUpdatedAt());
      }
      sceneViews.add(
          new NarrationResponse.SceneAudio(
              s.getId(),
              s.getSequenceNumber(),
              s.getTitle(),
              s.wordCount(),
              scriptProperties.estimateSeconds(s.wordCount()),
              view));
    }
    return new NarrationResponse(
        projectId,
        project.getStatus(),
        activeJob(projectId).map(WorkflowJob::getId).orElse(null),
        provider.name(),
        provider.model(),
        provider.isFree(),
        blockedReason(projectId),
        profiles.list(),
        new NarrationResponse.Counts(list.size(), ready, stale, list.size() - ready - stale),
        totalMs,
        list.stream().mapToInt(Scene::getDurationSeconds).sum(),
        sceneViews);
  }

  // ---------------------------------------------------------------- used by NarrationJobHandler

  /**
   * What to speak for one scene, or empty when the scene is gone or this job already produced its
   * audio (so a retried job does not pay twice).
   */
  public Optional<SceneSpeech> beginScene(UUID projectId, UUID sceneId, UUID profileId, UUID jobId) {
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    int index = -1;
    for (int i = 0; i < list.size(); i++) {
      if (list.get(i).getId().equals(sceneId)) {
        index = i;
      }
    }
    if (index < 0) {
      return Optional.empty();
    }
    Optional<Asset> existing = assets.findBySceneIdAndAssetType(sceneId, AssetType.NARRATION_AUDIO);
    if (existing.isPresent() && jobId.equals(existing.get().getGenerationJobId())) {
      return Optional.empty();
    }
    Scene scene = list.get(index);
    VoiceProfile profile = profiles.resolve(profileId);
    return Optional.of(
        new SceneSpeech(
            scene.getId(),
            scene.getSequenceNumber(),
            scene.getNarration(),
            index > 0 ? list.get(index - 1).getNarration() : null,
            index < list.size() - 1 ? list.get(index + 1).getNarration() : null,
            profile.getId(),
            profile.getVoiceId(),
            profile.getModelId(),
            profile.getSettings(),
            fingerprint(scene, profile)));
  }

  /** Writes the file and points the scene's narration asset at it; the old file goes after commit. */
  @Transactional
  public void saveAudio(UUID projectId, UUID jobId, SceneSpeech speech, SpeechResult result) {
    if (scenes.findByIdAndProjectId(speech.sceneId(), projectId).isEmpty()) {
      return; // deleted while the audio was being made
    }
    String fileName =
        "scene-%s-%s.%s"
            .formatted(
                speech.sceneId().toString().substring(0, 8),
                UUID.randomUUID().toString().substring(0, 6),
                result.extension());
    String path = WorkspaceStorage.projectPath(projectId, "audio", fileName);
    long size = storage.write(path, result.audio());
    Asset asset =
        assets
            .findBySceneIdAndAssetType(speech.sceneId(), AssetType.NARRATION_AUDIO)
            .orElseGet(() -> new Asset(projectId, speech.sceneId(), AssetType.NARRATION_AUDIO));
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("model", result.model());
    metadata.put("characters", result.characters());
    metadata.put("costUsd", result.costUsd());
    if (speech.voiceId() != null) {
      metadata.put("voiceId", speech.voiceId());
    }
    String previous =
        asset.replaceFile(
            path,
            fileName,
            size,
            result.mimeType(),
            provider.name(),
            result.durationMs(),
            speech.fingerprint(),
            speech.profileId(),
            jobId,
            metadata,
            result.words());
    assets.saveAndFlush(asset);
    if (previous != null && !previous.equals(path)) {
      storage.deleteAfterCommit(previous);
    }
  }

  // ---------------------------------------------------------------- types & helpers

  public record SceneSpeech(
      UUID sceneId,
      int sequenceNumber,
      String text,
      String previousText,
      String nextText,
      UUID profileId,
      String voiceId,
      String modelId,
      VoiceSettings settings,
      String fingerprint) {}

  /** Why narration cannot be generated now, or null when it can. */
  private String blockedReason(UUID projectId) {
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    if (list.isEmpty()) {
      return "Plan the scenes before generating narration";
    }
    Optional<Script> script = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId);
    if (script.isEmpty() || !list.getFirst().getScriptId().equals(script.get().getId())) {
      return "The scenes are out of date with the script; re-plan them before generating narration";
    }
    if (activeJob(projectId).isPresent()) {
      return "Narration is already being generated for this project";
    }
    return null;
  }

  private boolean upToDate(Asset audio, Scene scene, VoiceProfile profile) {
    return audio != null
        && audio.getSourceHash().equals(fingerprint(scene, profile))
        && storage.exists(audio.getStoragePath());
  }

  /** Provider, voice and narration: if any changes, the audio must be regenerated. */
  String fingerprint(Scene scene, VoiceProfile profile) {
    String source = provider.name() + "|" + profile.fingerprint() + "|" + scene.getNarration();
    try {
      return HexFormat.of()
          .formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private Map<UUID, Asset> audioByScene(UUID projectId) {
    return assets.findByProjectIdAndAssetType(projectId, AssetType.NARRATION_AUDIO).stream()
        .collect(Collectors.toMap(Asset::getSceneId, Function.identity()));
  }

  private Optional<WorkflowJob> activeJob(UUID projectId) {
    return jobRepository.findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
        projectId, JobType.NARRATION_GENERATION, EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

}
