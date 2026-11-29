package com.algocraft.codecraft.service;

import com.algocraft.codecraft.config.RenderProperties;
import com.algocraft.codecraft.dto.ai.YouTubeMetadata;
import com.algocraft.codecraft.dto.request.UpdateMetadataRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.MetadataResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Asset;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.PublishMetadata;
import com.algocraft.codecraft.model.ResearchFact;
import com.algocraft.codecraft.model.Scene;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.WorkflowJob;
import com.algocraft.codecraft.model.enums.AssetType;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import com.algocraft.codecraft.repository.AssetRepository;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.PublishMetadataRepository;
import com.algocraft.codecraft.repository.ResearchFactRepository;
import com.algocraft.codecraft.repository.ResearchSourceRepository;
import com.algocraft.codecraft.repository.SceneRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * YouTube metadata: AI-written titles, description, tags and hashtags, plus chapters from the
 * scene timings and a sources list from the research behind verified facts.
 */
@Service
@Transactional(readOnly = true)
public class PublishingService {

  static final int TITLE_LIMIT = 100;
  static final int DESCRIPTION_LIMIT = 5000;
  static final int TAGS_LIMIT = 500;
  static final long MIN_CHAPTER_MS = 10_000;

  private final VideoProjectRepository projects;
  private final PublishMetadataRepository metadata;
  private final ScriptRepository scripts;
  private final SceneRepository scenes;
  private final AssetRepository assets;
  private final ResearchFactRepository facts;
  private final ResearchSourceRepository sources;
  private final ChannelRepository channels;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final RenderProperties render;

  public PublishingService(
      VideoProjectRepository projects,
      PublishMetadataRepository metadata,
      ScriptRepository scripts,
      SceneRepository scenes,
      AssetRepository assets,
      ResearchFactRepository facts,
      ResearchSourceRepository sources,
      ChannelRepository channels,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      RenderProperties render) {
    this.projects = projects;
    this.metadata = metadata;
    this.scripts = scripts;
    this.scenes = scenes;
    this.assets = assets;
    this.facts = facts;
    this.sources = sources;
    this.channels = channels;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.render = render;
  }

  // ---------------------------------------------------------------- API

  @Transactional
  public JobResponse requestGeneration(UUID projectId, String idempotencyKey) {
    if (idempotencyKey != null) {
      var existing = jobRepository.findByIdempotencyKey(idempotencyKey);
      if (existing.isPresent()) {
        return JobResponse.from(existing.get());
      }
    }
    requireProject(projectId);
    if (scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId).filter(Script::isApproved).isEmpty()) {
      throw new ConflictException("Approve the script before writing YouTube metadata");
    }
    if (activeJob(projectId).isPresent()) {
      throw new ConflictException("YouTube metadata is already being written for this project");
    }
    return jobs.enqueue(JobType.METADATA_GENERATION, projectId, Map.of(), idempotencyKey);
  }

  public MetadataResponse get(UUID projectId) {
    requireProject(projectId);
    Optional<PublishMetadata> stored = metadata.findByProjectId(projectId);
    List<MetadataResponse.Chapter> chapters = chapters(projectId);
    List<MetadataResponse.Source> sourceList = sourcesForDescription(projectId);
    String full = stored.map(m -> fullDescription(m, chapters, sourceList)).orElse(null);
    return new MetadataResponse(
        projectId,
        activeJob(projectId).map(WorkflowJob::getId).orElse(null),
        stored.map(PublishingService::view).orElse(null),
        chapters,
        sourceList,
        full,
        stored.map(m -> warnings(m, chapters, full)).orElse(List.of()));
  }

  @Transactional
  public MetadataResponse update(UUID projectId, UpdateMetadataRequest request) {
    requireProject(projectId);
    PublishMetadata m =
        metadata
            .findByProjectId(projectId)
            .orElseThrow(() -> new ResourceNotFoundException("YouTube metadata of project", projectId));
    ConflictException.requireVersion(request.version(), m.getVersion(), "YouTube metadata");
    m.edit(
        request.title(),
        request.description(),
        clean(request.tags(), false),
        clean(request.hashtags(), true),
        request.includeChapters(),
        request.includeSources());
    metadata.saveAndFlush(m);
    return get(projectId);
  }

  // ---------------------------------------------------------------- used by the job handlers

  public PromptInput promptInput(UUID projectId) {
    VideoProject project = requireProject(projectId);
    Script script =
        scripts
            .findFirstByProjectIdOrderByVersionNumberDesc(projectId)
            .filter(Script::isApproved)
            .orElseThrow(() -> new NonRetryableException("The script is not approved"));
    List<String> verified =
        facts.findByProjectIdOrderBySortOrderAsc(projectId).stream()
            .filter(f -> f.getVerificationStatus() == VerificationStatus.VERIFIED)
            .map(ResearchFact::getClaim)
            .limit(12)
            .toList();
    return new PromptInput(
        channels.findById(project.getChannelId()).map(Channel::getName).orElse(""),
        project.getTitle(),
        project.getAudienceLevel().name(),
        Math.max(1, Math.round(totalMs(projectId) / 60_000f)),
        project.getResearchSummary() == null ? "" : project.getResearchSummary(),
        script.getSections().stream().map(ScriptSection::heading).toList(),
        verified);
  }

  @Transactional
  public void saveGenerated(UUID projectId, UUID jobId, YouTubeMetadata generated) {
    PublishMetadata m = metadata.findByProjectId(projectId).orElseGet(() -> new PublishMetadata(projectId));
    m.applyGenerated(
        generated.titles().stream().map(String::strip).toList(),
        generated.description(),
        clean(generated.tags(), false),
        clean(generated.hashtags(), true),
        jobId);
    metadata.saveAndFlush(m);
  }

  /** Everything the export writes, assembled the same way the Publish tab shows it. */
  public Optional<ExportText> exportText(UUID projectId) {
    return metadata
        .findByProjectId(projectId)
        .map(
            m -> {
              var chapters = chapters(projectId);
              var sourceList = sourcesForDescription(projectId);
              return new ExportText(
                  m.getTitle(), fullDescription(m, chapters, sourceList), m.getTags(), m.getHashtags(), chapters, sourceList);
            });
  }

  public record ExportText(
      String title,
      String description,
      List<String> tags,
      List<String> hashtags,
      List<MetadataResponse.Chapter> chapters,
      List<MetadataResponse.Source> sources) {}

  public record PromptInput(
      String channelName,
      String title,
      String audience,
      int minutes,
      String summary,
      List<String> sections,
      List<String> facts) {}

  // ---------------------------------------------------------------- chapters, sources, description

  /**
   * One chapter per script section, starting where its first scene starts in the video (scene
   * length = narration audio + the render's pause). Follows YouTube's rules: first at 0:00, at
   * least 3 chapters, each at least 10 seconds — otherwise no chapters.
   */
  List<MetadataResponse.Chapter> chapters(UUID projectId) {
    List<Scene> list = scenes.findByProjectIdOrderBySequenceNumberAsc(projectId);
    if (list.isEmpty()) {
      return List.of();
    }
    Map<UUID, Long> audioMs =
        assets.findByProjectIdAndAssetType(projectId, AssetType.NARRATION_AUDIO).stream()
            .filter(a -> a.getSceneId() != null && a.getDurationMs() != null)
            .collect(Collectors.toMap(Asset::getSceneId, Asset::getDurationMs));
    List<ScriptSection> sections =
        scripts.findById(list.getFirst().getScriptId()).map(Script::getSections).orElse(List.of());

    List<long[]> starts = new ArrayList<>(); // [startMs, sectionIndex]
    long t = 0;
    Integer current = null;
    for (Scene s : list) {
      Integer section = s.getSectionIndex();
      if (starts.isEmpty() || (section != null && !section.equals(current))) {
        starts.add(new long[] {t, section == null ? -1 : section});
        current = section;
      }
      t += audioMs.getOrDefault(s.getId(), s.getDurationSeconds() * 1000L) + render.sceneGapMs();
    }
    long total = t;
    // Merge chapters that would be shorter than YouTube allows into the previous one.
    List<long[]> merged = new ArrayList<>();
    for (int i = 0; i < starts.size(); i++) {
      long end = i + 1 < starts.size() ? starts.get(i + 1)[0] : total;
      if (!merged.isEmpty() && end - starts.get(i)[0] < MIN_CHAPTER_MS) {
        continue;
      }
      merged.add(starts.get(i));
    }
    if (merged.size() < 3) {
      return List.of();
    }
    merged.getFirst()[0] = 0;
    List<MetadataResponse.Chapter> chapters = new ArrayList<>();
    for (long[] c : merged) {
      int idx = (int) c[1];
      String title = idx >= 0 && idx < sections.size() ? sections.get(idx).heading() : "Part " + (chapters.size() + 1);
      chapters.add(new MetadataResponse.Chapter(timestamp(c[0], total), c[0], title));
    }
    return chapters;
  }

  /** Pages behind verified facts, in research order. */
  List<MetadataResponse.Source> sourcesForDescription(UUID projectId) {
    Set<UUID> used =
        facts.findByProjectIdOrderBySortOrderAsc(projectId).stream()
            .filter(f -> f.getVerificationStatus() == VerificationStatus.VERIFIED && f.getSourceId() != null)
            .map(ResearchFact::getSourceId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    return sources.findByProjectIdOrderByCreatedAtAsc(projectId).stream()
        .filter(s -> used.contains(s.getId()))
        .map(s -> new MetadataResponse.Source(s.getTitle() == null ? s.getUrl() : s.getTitle(), s.getUrl()))
        .toList();
  }

  static String fullDescription(
      PublishMetadata m, List<MetadataResponse.Chapter> chapters, List<MetadataResponse.Source> sourceList) {
    StringBuilder sb = new StringBuilder(m.getDescription().strip());
    if (m.isIncludeChapters() && !chapters.isEmpty()) {
      sb.append("\n\nChapters\n");
      chapters.forEach(c -> sb.append(c.time()).append(' ').append(c.title()).append('\n'));
    }
    if (m.isIncludeSources() && !sourceList.isEmpty()) {
      sb.append("\nSources\n");
      sourceList.forEach(s -> sb.append("- ").append(s.title()).append(": ").append(s.url()).append('\n'));
    }
    if (!m.getHashtags().isEmpty()) {
      sb.append('\n').append(String.join(" ", m.getHashtags()));
    }
    return sb.toString().strip();
  }

  static List<String> warnings(PublishMetadata m, List<MetadataResponse.Chapter> chapters, String full) {
    List<String> out = new ArrayList<>();
    if (m.getTitle().length() > 70) {
      out.add("Titles over 70 characters are cut off in search results");
    }
    if (full != null && full.length() > DESCRIPTION_LIMIT) {
      out.add("The description is over YouTube's 5,000-character limit");
    }
    int tagChars = m.getTags().stream().mapToInt(String::length).sum() + Math.max(0, m.getTags().size() - 1);
    if (tagChars > TAGS_LIMIT) {
      out.add("Tags are over YouTube's 500-character limit");
    }
    if (m.isIncludeChapters() && chapters.isEmpty()) {
      out.add("No chapters: YouTube needs at least 3 chapters of 10 seconds or more");
    }
    if (m.getHashtags().size() > 15) {
      out.add("YouTube ignores all hashtags when there are more than 15");
    }
    return out;
  }

  /** {@code m:ss}, or {@code h:mm:ss} for videos of an hour or more. */
  static String timestamp(long ms, long totalMs) {
    long s = ms / 1000;
    return totalMs >= 3_600_000
        ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
        : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
  }

  /** Trimmed, de-duplicated; hashtags keep their '#', tags lose stray commas. */
  static List<String> clean(List<String> values, boolean hashtags) {
    Map<String, String> unique = new LinkedHashMap<>();
    for (String v : values) {
      String s = v.strip();
      if (!hashtags) {
        s = s.replace(",", " ").replaceAll("\\s+", " ").strip();
      }
      if (!s.isEmpty()) {
        unique.putIfAbsent(s.toLowerCase(Locale.ROOT), s);
      }
    }
    return List.copyOf(unique.values());
  }

  private long totalMs(UUID projectId) {
    Map<UUID, Long> audio =
        assets.findByProjectIdAndAssetType(projectId, AssetType.NARRATION_AUDIO).stream()
            .filter(a -> a.getSceneId() != null && a.getDurationMs() != null)
            .collect(Collectors.toMap(Asset::getSceneId, Asset::getDurationMs));
    return scenes.findByProjectIdOrderBySequenceNumberAsc(projectId).stream()
        .mapToLong(s -> audio.getOrDefault(s.getId(), s.getDurationSeconds() * 1000L) + render.sceneGapMs())
        .sum();
  }

  private static MetadataResponse.Metadata view(PublishMetadata m) {
    return new MetadataResponse.Metadata(
        m.getTitle(),
        m.getTitleOptions(),
        m.getDescription(),
        m.getTags(),
        m.getHashtags(),
        m.isIncludeChapters(),
        m.isIncludeSources(),
        m.isEdited(),
        m.getUpdatedAt(),
        m.getVersion());
  }

  private Optional<WorkflowJob> activeJob(UUID projectId) {
    return jobRepository.findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
        projectId, JobType.METADATA_GENERATION, EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

}
