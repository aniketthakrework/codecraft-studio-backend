package com.algocraft.codecraft.service;

import com.algocraft.codecraft.config.RenderProperties;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.NarrationResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.dto.response.RenderResponse;
import com.algocraft.codecraft.dto.response.VisualsResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.WordTiming;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.JobFinishedEvent;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.algocraft.codecraft.service.render.FfmpegLocator;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Final video: readiness checks, render requests, storing the MP4 and subtitles, and video
 * approval. The {@code RenderJobHandler} runs FFmpeg; this service owns the data and rules.
 */
@Service
@Transactional(readOnly = true)
public class RenderService {

  private static final DateTimeFormatter STAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

  private final VideoProjectRepository projects;
  private final ScriptRepository scripts;
  private final SceneRepository scenes;
  private final AssetRepository assets;
  private final NarrationService narration;
  private final VisualService visuals;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final WorkspaceStorage storage;
  private final FfmpegLocator ffmpeg;
  private final MusicService music;
  private final RenderProperties properties;
  private final Clock clock;

  public RenderService(
      VideoProjectRepository projects,
      ScriptRepository scripts,
      SceneRepository scenes,
      AssetRepository assets,
      NarrationService narration,
      VisualService visuals,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      WorkspaceStorage storage,
      FfmpegLocator ffmpeg,
      MusicService music,
      RenderProperties properties,
      Clock clock) {
    this.projects = projects;
    this.scripts = scripts;
    this.scenes = scenes;
    this.assets = assets;
    this.narration = narration;
    this.visuals = visuals;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.storage = storage;
    this.ffmpeg = ffmpeg;
    this.music = music;
    this.properties = properties;
    this.clock = clock;
  }

  // ---------------------------------------------------------------- API

  @Transactional
  public JobResponse request(UUID projectId, String idempotencyKey) {
    if (idempotencyKey != null) {
      var existing = jobRepository.findByIdempotencyKey(idempotencyKey);
      if (existing.isPresent()) {
        return JobResponse.from(existing.get());
      }
    }
    VideoProject project = requireProject(projectId);
    String blocked = blockedReason(checklist(projectId));
    if (blocked != null) {
      throw new ConflictException(blocked);
    }
    project.startRender();
    return jobs.enqueue(JobType.VIDEO_RENDER, projectId, Map.of(), idempotencyKey);
  }

  public RenderResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<RenderResponse.Check> checks = checklist(projectId);
    String blocked = blockedReason(checks);
    Optional<Asset> video = projectAsset(projectId, AssetType.VIDEO_RENDER);
    Optional<Asset> subtitles = projectAsset(projectId, AssetType.SUBTITLES);
    RenderResponse.Video view =
        video
            .filter(v -> storage.exists(v.getStoragePath()))
            .map(
                v ->
                    new RenderResponse.Video(
                        v.getId(),
                        contentUrl(v),
                        subtitles.map(RenderService::contentUrl).orElse(null),
                        subtitles.map(s -> "/api/v1/assets/" + s.getId() + "/subtitles.vtt").orElse(null),
                        v.getFileSize(),
                        v.getDurationMs() == null ? 0 : v.getDurationMs(),
                        v.getGenerationMetadata().get("scenes") instanceof Number n ? n.intValue() : 0,
                        !v.getSourceHash().equals(currentFingerprint(projectId)),
                        v.getUpdatedAt()))
            .orElse(null);
    return new RenderResponse(
        projectId,
        project.getStatus(),
        activeJob(projectId).map(WorkflowJob::getId).orElse(null),
        blocked == null,
        blocked,
        checks,
        new RenderResponse.Settings(
            properties.width(),
            properties.height(),
            properties.fps(),
            properties.subtitleTrack(),
            properties.sceneFadeSeconds()),
        music.get(projectId).orElse(null),
        view);
  }

  /** PLAN: approve the final video after review. */
  @Transactional
  public ProjectResponse approve(UUID projectId) {
    VideoProject project = requireProject(projectId);
    if (projectAsset(projectId, AssetType.VIDEO_RENDER).isEmpty()) {
      throw new ConflictException("Render the video before approving it");
    }
    project.approveVideo();
    return ProjectResponse.from(projects.saveAndFlush(project));
  }

  // ---------------------------------------------------------------- used by RenderJobHandler

  /** Everything FFmpeg needs, in scene order. Re-enters RENDERING on a manual retry. */
  @Transactional
  public RenderInput beginRender(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<RenderResponse.Check> checks = checklist(projectId).stream()
        .filter(c -> !"job".equals(c.key()))
        .toList();
    String blocked = blockedReason(checks);
    if (blocked != null) {
      throw new NonRetryableException("Not ready to render: " + blocked);
    }
    if (project.getStatus() != ProjectStatus.RENDERING) {
      try {
        project.startRender();
      } catch (ConflictException e) {
        throw new NonRetryableException(e.getMessage());
      }
    }
    Path ffmpegPath = ffmpeg.ffmpeg().orElseThrow(() -> new NonRetryableException("FFmpeg not found"));
    Map<UUID, Asset> audio = byScene(projectId, AssetType.NARRATION_AUDIO);
    Map<UUID, List<Asset>> frames =
        assets.findByProjectIdAndAssetTypeOrderByPartIndexAsc(projectId, AssetType.VISUAL_FRAME).stream()
            .collect(Collectors.groupingBy(Asset::getSceneId));
    List<SceneInput> inputs = new ArrayList<>();
    for (Scene s : scenes.findByProjectIdOrderBySequenceNumberAsc(projectId)) {
      Asset a = audio.get(s.getId());
      List<Asset> f = frames.getOrDefault(s.getId(), List.of());
      if (a == null || f.isEmpty()) {
        throw new NonRetryableException("Scene %d has no narration or visuals".formatted(s.getSequenceNumber()));
      }
      long audioMs = a.getDurationMs() == null ? s.getDurationSeconds() * 1000L : a.getDurationMs();
      inputs.add(
          new SceneInput(
              s.getSequenceNumber(),
              storage.resolve(a.getStoragePath()),
              audioMs,
              a.getTimings(),
              f.stream()
                  .map(
                      fr ->
                          new FrameInput(
                              storage.resolve(fr.getStoragePath()),
                              fr.getGenerationMetadata().get("atFraction") instanceof Number n
                                  ? n.doubleValue()
                                  : 0))
                  .toList()));
    }
    return new RenderInput(ffmpegPath, inputs, music.track(projectId).orElse(null), currentFingerprint(projectId));
  }

  /** Moves the finished MP4 into place, stores the subtitles, and puts the video in review. */
  @Transactional
  public void saveRender(
      UUID projectId, UUID jobId, Path video, String srt, long durationMs, int sceneCount, String fingerprint) {
    String stamp = STAMP.format(clock.instant());
    String videoName = "video-" + stamp + ".mp4";
    String videoPath = WorkspaceStorage.projectPath(projectId, "renders", videoName);
    long size = storage.moveIn(video, videoPath);
    Map<String, Object> meta = new HashMap<>();
    meta.put("scenes", sceneCount);
    meta.put("width", properties.width());
    meta.put("height", properties.height());
    meta.put("fps", properties.fps());
    replace(projectId, AssetType.VIDEO_RENDER, videoPath, videoName, size, "video/mp4", durationMs, fingerprint, jobId, meta);

    String srtName = "subtitles-" + stamp + ".srt";
    String srtPath = WorkspaceStorage.projectPath(projectId, "subtitles", srtName);
    long srtSize = storage.write(srtPath, srt.getBytes(StandardCharsets.UTF_8));
    replace(projectId, AssetType.SUBTITLES, srtPath, srtName, srtSize, "application/x-subrip", durationMs, fingerprint, jobId, Map.of());

    requireProject(projectId).completeRender();
  }

  /** A render that did not succeed must not leave the project stuck in RENDERING. */
  @EventListener
  @Transactional
  public void onJobFinished(JobFinishedEvent event) {
    if (event.type() != JobType.VIDEO_RENDER
        || event.status() == JobStatus.SUCCEEDED
        || event.projectId() == null) {
      return;
    }
    boolean hasVideo = projectAsset(event.projectId(), AssetType.VIDEO_RENDER).isPresent();
    projects.findById(event.projectId()).ifPresent(p -> p.abandonRender(hasVideo));
  }

  // ---------------------------------------------------------------- types & helpers

  public record FrameInput(Path file, double atFraction) {}

  public record SceneInput(
      int sequenceNumber, Path audio, long audioMs, List<WordTiming> words, List<FrameInput> frames) {}

  /**
   * @param music background track, or null
   */
  public record RenderInput(
      Path ffmpeg, List<SceneInput> scenes, MusicService.Track music, String fingerprint) {}

  /** Requirements in the order a person would fix them. */
  List<RenderResponse.Check> checklist(UUID projectId) {
    List<RenderResponse.Check> checks = new ArrayList<>();
    Optional<Script> script = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId);
    boolean approved = script.map(Script::isApproved).orElse(false);
    checks.add(
        new RenderResponse.Check(
            "script",
            "Script approved",
            approved,
            approved ? null : "Approve the latest script version"));

    NarrationResponse voice = narration.get(projectId);
    VisualsResponse pictures = visuals.get(projectId);
    boolean scenesOk = voice.counts().scenes() > 0 && !isStaleScenes(voice.blockedReason());
    checks.add(
        new RenderResponse.Check(
            "scenes",
            "Scenes planned from the current script",
            scenesOk,
            scenesOk ? null : voice.counts().scenes() == 0 ? "Plan the scenes" : "Re-plan the scenes for the current script"));

    var n = voice.counts();
    boolean voiceOk = n.scenes() > 0 && n.ready() == n.scenes();
    checks.add(
        new RenderResponse.Check(
            "narration",
            "Narration for every scene",
            voiceOk,
            voiceOk ? null : "%d of %d scenes need narration".formatted(n.missing() + n.stale(), n.scenes())));

    var v = pictures.counts();
    boolean visualsOk = v.scenes() > 0 && v.ready() == v.scenes();
    checks.add(
        new RenderResponse.Check(
            "visuals",
            "Visuals for every scene",
            visualsOk,
            visualsOk ? null : "%d of %d scenes need visuals".formatted(v.missing() + v.stale(), v.scenes())));

    boolean hasFfmpeg = ffmpeg.ffmpeg().isPresent();
    checks.add(
        new RenderResponse.Check(
            "ffmpeg",
            "FFmpeg installed",
            hasFfmpeg,
            hasFfmpeg ? null : "Install FFmpeg (winget install Gyan.FFmpeg) or set FFMPEG_PATH"));

    boolean idle = activeJob(projectId).isEmpty();
    checks.add(
        new RenderResponse.Check(
            "job", "No render running", idle, idle ? null : "The video is already being rendered"));
    return checks;
  }

  private static boolean isStaleScenes(String narrationBlocked) {
    return narrationBlocked != null && narrationBlocked.contains("out of date");
  }

  private static String blockedReason(List<RenderResponse.Check> checks) {
    return checks.stream().filter(c -> !c.ok()).map(RenderResponse.Check::detail).findFirst().orElse(null);
  }

  /** What the render is made of; any change makes an existing video out of date. */
  String currentFingerprint(UUID projectId) {
    StringBuilder source =
        new StringBuilder(
            "%dx%d@%d|gap=%d|xf=%.2f|sf=%.2f|"
                .formatted(
                    properties.width(),
                    properties.height(),
                    properties.fps(),
                    properties.sceneGapMs(),
                    properties.crossfadeSeconds(),
                    properties.sceneFadeSeconds()));
    music
        .track(projectId)
        .ifPresent(t -> source.append("music=").append(t.storagePath()).append('@').append(t.volume()).append('|'));
    Map<UUID, Asset> audio = byScene(projectId, AssetType.NARRATION_AUDIO);
    Map<UUID, List<Asset>> frames =
        assets.findByProjectIdAndAssetTypeOrderByPartIndexAsc(projectId, AssetType.VISUAL_FRAME).stream()
            .collect(Collectors.groupingBy(Asset::getSceneId));
    for (Scene s : scenes.findByProjectIdOrderBySequenceNumberAsc(projectId)) {
      Asset a = audio.get(s.getId());
      source.append(s.getId()).append(':').append(a == null ? "-" : a.getStoragePath());
      for (Asset f : frames.getOrDefault(s.getId(), List.of())) {
        source.append(',').append(f.getStoragePath());
      }
      source.append(';');
    }
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(source.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private void replace(
      UUID projectId,
      AssetType type,
      String path,
      String fileName,
      long size,
      String mime,
      long durationMs,
      String fingerprint,
      UUID jobId,
      Map<String, Object> meta) {
    Asset asset = projectAsset(projectId, type).orElseGet(() -> new Asset(projectId, null, type));
    String previous =
        asset.replaceFile(
            path, fileName, size, mime, "ffmpeg", durationMs, fingerprint, null, jobId, meta, List.of());
    assets.saveAndFlush(asset);
    if (previous != null && !previous.equals(path)) {
      storage.deleteAfterCommit(previous);
    }
  }

  private Optional<Asset> projectAsset(UUID projectId, AssetType type) {
    return assets.findByProjectIdAndAssetType(projectId, type).stream()
        .filter(a -> a.getSceneId() == null)
        .findFirst();
  }

  private Map<UUID, Asset> byScene(UUID projectId, AssetType type) {
    return assets.findByProjectIdAndAssetType(projectId, type).stream()
        .filter(a -> a.getSceneId() != null)
        .collect(Collectors.toMap(Asset::getSceneId, a -> a));
  }

  private static String contentUrl(Asset a) {
    return "/api/v1/assets/" + a.getId() + "/content";
  }

  private Optional<WorkflowJob> activeJob(UUID projectId) {
    return jobRepository.findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
        projectId, JobType.VIDEO_RENDER, EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }
}
