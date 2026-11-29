package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.response.ExportResponse;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.RenderResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.ExportPackage;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.repository.ApiUsageRepository;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.ExportPackageRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The export package for a manual YouTube upload (PLAN.md step 10): checks that everything is
 * ready, provides what the {@code ExportJobHandler} writes, and records the result.
 */
@Service
@Transactional(readOnly = true)
public class ExportService {

  /** The files of a package, in the order PLAN.md lists them. */
  public static final List<String> FILE_NAMES =
      List.of(
          "final-video.mp4",
          "thumbnail.png",
          "subtitles.srt",
          "title.txt",
          "description.txt",
          "tags.txt",
          "production-metadata.json");

  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

  private final VideoProjectRepository projects;
  private final ExportPackageRepository packages;
  private final AssetRepository assets;
  private final ScriptRepository scripts;
  private final SceneRepository scenes;
  private final ChannelRepository channels;
  private final ApiUsageRepository usage;
  private final RenderService render;
  private final MusicService music;
  private final PublishingService publishing;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final WorkspaceStorage storage;
  private final Clock clock;

  public ExportService(
      VideoProjectRepository projects,
      ExportPackageRepository packages,
      AssetRepository assets,
      ScriptRepository scripts,
      SceneRepository scenes,
      ChannelRepository channels,
      ApiUsageRepository usage,
      RenderService render,
      MusicService music,
      PublishingService publishing,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      WorkspaceStorage storage,
      Clock clock) {
    this.projects = projects;
    this.packages = packages;
    this.assets = assets;
    this.scripts = scripts;
    this.scenes = scenes;
    this.channels = channels;
    this.usage = usage;
    this.render = render;
    this.music = music;
    this.publishing = publishing;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.storage = storage;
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
    requireProject(projectId);
    String blocked = blockedReason(checklist(projectId, true));
    if (blocked != null) {
      throw new ConflictException(blocked);
    }
    return jobs.enqueue(JobType.EXPORT_PACKAGE, projectId, Map.of(), idempotencyKey);
  }

  public ExportResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<RenderResponse.Check> checks = checklist(projectId, true);
    String blocked = blockedReason(checks);
    ExportResponse.Package latest =
        packages
            .findFirstByProjectIdOrderByCreatedAtDesc(projectId)
            .map(
                p ->
                    new ExportResponse.Package(
                        p.getId(),
                        storage.resolve(p.getFolder()).toString(),
                        p.getFiles().stream()
                            .map(
                                f ->
                                    new ExportResponse.File(
                                        f.name(),
                                        f.size(),
                                        "/api/v1/projects/%s/export/files/%s".formatted(projectId, f.name())))
                            .toList(),
                        p.getCreatedAt()))
            .orElse(null);
    return new ExportResponse(
        projectId,
        project.getStatus(),
        activeJob(projectId).map(WorkflowJob::getId).orElse(null),
        blocked == null,
        blocked,
        checks,
        latest);
  }

  /** A file of the newest package, for download. Only the package's own files are served. */
  public Path file(UUID projectId, String name) {
    ExportPackage p =
        packages
            .findFirstByProjectIdOrderByCreatedAtDesc(projectId)
            .orElseThrow(() -> new ResourceNotFoundException("Export of project", projectId));
    if (!FILE_NAMES.contains(name) || !p.contains(name)) {
      throw new ResourceNotFoundException("Export file '" + name + "' of project", projectId);
    }
    Path path = storage.resolve(p.getFolder() + "/" + name);
    if (!java.nio.file.Files.isRegularFile(path)) {
      throw new ResourceNotFoundException("Export file '" + name + "' of project", projectId);
    }
    return path;
  }

  // ---------------------------------------------------------------- used by ExportJobHandler

  /** What goes into the package. Checked again here: things may have changed since the request. */
  public ExportInput beginExport(UUID projectId) {
    VideoProject project = requireProject(projectId);
    String blocked = blockedReason(checklist(projectId, false));
    if (blocked != null) {
      throw new NonRetryableException("Not ready to export: " + blocked);
    }
    Asset video = projectAsset(projectId, AssetType.VIDEO_RENDER).orElseThrow();
    Asset thumbnail = projectAsset(projectId, AssetType.THUMBNAIL).orElseThrow();
    Asset subtitles = projectAsset(projectId, AssetType.SUBTITLES).orElseThrow();
    PublishingService.ExportText text = publishing.exportText(projectId).orElseThrow();
    String folder =
        "exports/%s-%s"
            .formatted(slug(project.getTitle()), STAMP.format(clock.instant().atZone(ZoneId.systemDefault())));
    return new ExportInput(
        folder,
        storage.resolve(video.getStoragePath()),
        storage.resolve(thumbnail.getStoragePath()),
        storage.resolve(subtitles.getStoragePath()),
        text,
        productionMetadata(project, video, text));
  }

  @Transactional
  public void saveExport(UUID projectId, UUID jobId, String folder, List<ExportPackage.ExportFile> files) {
    packages.saveAndFlush(new ExportPackage(projectId, folder, files, jobId));
    requireProject(projectId).markExported();
  }

  public record ExportInput(
      String folder,
      Path video,
      Path thumbnail,
      Path subtitles,
      PublishingService.ExportText text,
      Map<String, Object> productionMetadata) {}

  // ---------------------------------------------------------------- helpers

  List<RenderResponse.Check> checklist(UUID projectId, boolean includeJob) {
    VideoProject project = requireProject(projectId);
    List<RenderResponse.Check> checks = new ArrayList<>();
    RenderResponse r = render.get(projectId);
    boolean hasVideo = r.video() != null;
    boolean current = hasVideo && !r.video().stale();
    checks.add(
        new RenderResponse.Check(
            "video",
            "Video rendered and up to date",
            current,
            current ? null : hasVideo ? "Render the video again: its narration or visuals changed" : "Render the video"));
    boolean approved =
        project.getStatus() == ProjectStatus.APPROVED || project.getStatus() == ProjectStatus.EXPORTED;
    checks.add(
        new RenderResponse.Check(
            "approved", "Video approved", approved, approved ? null : "Approve the video on the Render tab"));
    boolean thumb = projectAsset(projectId, AssetType.THUMBNAIL).filter(a -> storage.exists(a.getStoragePath())).isPresent();
    checks.add(
        new RenderResponse.Check("thumbnail", "Thumbnail", thumb, thumb ? null : "Make the thumbnail"));
    boolean meta = publishing.exportText(projectId).isPresent();
    checks.add(
        new RenderResponse.Check(
            "metadata", "Title, description and tags", meta, meta ? null : "Write the YouTube metadata"));
    if (includeJob) {
      boolean idle = activeJob(projectId).isEmpty();
      checks.add(
          new RenderResponse.Check(
              "job", "No export running", idle, idle ? null : "The package is already being exported"));
    }
    return checks;
  }

  private Map<String, Object> productionMetadata(
      VideoProject project, Asset video, PublishingService.ExportText text) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("generatedBy", "CodeCraft Studio");
    m.put("generatedAt", clock.instant().toString());
    m.put("channel", channels.findById(project.getChannelId()).map(Channel::getName).orElse(null));

    Map<String, Object> p = new LinkedHashMap<>();
    p.put("id", project.getId().toString());
    p.put("title", project.getTitle());
    p.put("format", project.getVideoFormat().name());
    p.put("language", project.getLanguage());
    p.put("audience", project.getAudienceLevel().name());
    m.put("project", p);

    scripts
        .findFirstByProjectIdOrderByVersionNumberDesc(project.getId())
        .ifPresent(
            s -> {
              Map<String, Object> script = new LinkedHashMap<>();
              script.put("version", s.getVersionNumber());
              script.put("wordCount", s.getWordCount());
              script.put("approvedAt", s.getApprovedAt() == null ? null : s.getApprovedAt().toString());
              m.put("script", script);
            });

    Map<String, Object> v = new LinkedHashMap<>(video.getGenerationMetadata());
    v.put("durationMs", video.getDurationMs());
    v.put("fileSize", video.getFileSize());
    v.put("renderedAt", video.getUpdatedAt().toString());
    m.put("video", v);

    var sceneList = scenes.findByProjectIdOrderBySequenceNumberAsc(project.getId());
    Map<String, Long> visualTypes =
        sceneList.stream()
            .collect(Collectors.groupingBy(s -> s.getVisualType().name(), LinkedHashMap::new, Collectors.counting()));
    m.put("scenes", Map.of("count", sceneList.size(), "visualTypes", visualTypes));

    List<String> voiceProviders =
        assets.findByProjectIdAndAssetType(project.getId(), AssetType.NARRATION_AUDIO).stream()
            .map(Asset::getProvider)
            .distinct()
            .toList();
    m.put("narration", Map.of("providers", voiceProviders));

    m.put(
        "music",
        music
            .get(project.getId())
            .map(
                mu -> {
                  Map<String, Object> mm = new LinkedHashMap<>();
                  mm.put("file", mu.originalName());
                  mm.put("license", mu.license());
                  mm.put("volume", mu.volume());
                  return (Object) mm;
                })
            .orElse(null));

    m.put("chapters", text.chapters());
    m.put("sources", text.sources());
    Map<String, Object> ai = new LinkedHashMap<>();
    ai.put("providers", usage.providersForProject(project.getId()));
    ai.put("estimatedCostUsd", usage.totalCostForProject(project.getId()));
    m.put("ai", ai);
    return m;
  }

  /** "How Java HashMap Works Internally" → "how-java-hashmap-works-internally". */
  static String slug(String title) {
    String ascii =
        Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    String slug = ascii.replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    if (slug.length() > 50) {
      slug = slug.substring(0, 50).replaceAll("-[^-]*$", "");
    }
    return slug.isEmpty() ? "video" : slug;
  }

  private static String blockedReason(List<RenderResponse.Check> checks) {
    return checks.stream().filter(c -> !c.ok()).map(RenderResponse.Check::detail).findFirst().orElse(null);
  }

  private Optional<Asset> projectAsset(UUID projectId, AssetType type) {
    return assets.findByProjectIdAndAssetType(projectId, type).stream()
        .filter(a -> a.getSceneId() == null)
        .findFirst();
  }

  private Optional<WorkflowJob> activeJob(UUID projectId) {
    return jobRepository.findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
        projectId, JobType.EXPORT_PACKAGE, EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

}
