package com.algocraft.codecraft.service;

import com.algocraft.codecraft.config.ScriptProperties;
import com.algocraft.codecraft.dto.ai.ScriptDraft;
import com.algocraft.codecraft.dto.ai.ScriptSectionDraft;
import com.algocraft.codecraft.dto.request.ApproveScriptRequest;
import com.algocraft.codecraft.dto.request.GenerateScriptRequest;
import com.algocraft.codecraft.dto.request.UpdateScriptRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ScriptResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.ResearchFact;
import com.algocraft.codecraft.model.Script;
import com.algocraft.codecraft.model.ScriptSection;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.ScriptOrigin;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.ResearchFactRepository;
import com.algocraft.codecraft.repository.ScriptRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.JobFinishedEvent;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Versioned scripts for a project: generation requests, hand edits, approval and history. The
 * {@code ScriptJobHandler} calls the AI; this service owns the data and rules.
 */
@Service
@Transactional(readOnly = true)
public class ScriptService {

  private static final Logger log = LoggerFactory.getLogger(ScriptService.class);

  private final VideoProjectRepository projects;
  private final ScriptRepository scripts;
  private final ResearchFactRepository facts;
  private final ChannelRepository channels;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final ScriptProperties properties;
  private final Clock clock;

  public ScriptService(
      VideoProjectRepository projects,
      ScriptRepository scripts,
      ResearchFactRepository facts,
      ChannelRepository channels,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      ScriptProperties properties,
      Clock clock) {
    this.projects = projects;
    this.scripts = scripts;
    this.facts = facts;
    this.channels = channels;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.properties = properties;
    this.clock = clock;
  }

  // ---------------------------------------------------------------- API

  /**
   * Queues a whole-script generation, or a rewrite of one section when {@code sectionIndex} is set.
   * A repeated idempotency key returns the same job.
   */
  @Transactional
  public JobResponse requestGeneration(
      UUID projectId, GenerateScriptRequest request, String idempotencyKey) {
    if (idempotencyKey != null) {
      var existing = jobRepository.findByIdempotencyKey(idempotencyKey);
      if (existing.isPresent()) {
        return JobResponse.from(existing.get());
      }
    }
    VideoProject project = requireProject(projectId);
    Integer sectionIndex = request == null ? null : request.sectionIndex();
    String instructions = request == null ? null : blankToNull(request.instructions());
    if (sectionIndex != null) {
      Script current =
          scripts
              .findFirstByProjectIdOrderByVersionNumberDesc(projectId)
              .orElseThrow(
                  () -> new ConflictException("Generate a script before rewriting a section"));
      if (sectionIndex >= current.getSections().size()) {
        throw new BadRequestException(
            "Section %d does not exist; the script has %d sections"
                .formatted(sectionIndex + 1, current.getSections().size()));
      }
    }
    if (verifiedFacts(projectId).isEmpty()) {
      throw new ConflictException(
          "Verify at least one research fact first: scripts are written only from verified facts");
    }
    project.startScript();
    Map<String, Object> payload = new HashMap<>();
    if (sectionIndex != null) {
      payload.put("sectionIndex", sectionIndex);
    }
    if (instructions != null) {
      payload.put("instructions", instructions);
    }
    return jobs.enqueue(JobType.SCRIPT_GENERATION, projectId, payload, idempotencyKey);
  }

  public ScriptResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<Script> versions = scripts.findByProjectIdOrderByVersionNumberDesc(projectId);
    Script current = versions.isEmpty() ? null : versions.getFirst();
    List<ResearchFact> factList = facts.findByProjectIdOrderBySortOrderAsc(projectId);

    Map<UUID, List<Integer>> usage = new HashMap<>();
    if (current != null) {
      List<ScriptSection> sections = current.getSections();
      for (int i = 0; i < sections.size(); i++) {
        for (UUID id : sections.get(i).factIds()) {
          usage.computeIfAbsent(id, k -> new ArrayList<>()).add(i);
        }
      }
    }
    List<ScriptResponse.FactRef> refs =
        factList.stream()
            .filter(
                f ->
                    f.getVerificationStatus() == VerificationStatus.VERIFIED
                        || usage.containsKey(f.getId()))
            .map(
                f ->
                    new ScriptResponse.FactRef(
                        f.getId(),
                        f.getClaim(),
                        f.getVerificationStatus(),
                        f.getSourceId(),
                        usage.getOrDefault(f.getId(), List.of())))
            .toList();
    int verified =
        (int)
            factList.stream()
                .filter(f -> f.getVerificationStatus() == VerificationStatus.VERIFIED)
                .count();
    UUID activeJob =
        jobRepository
            .findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
                projectId,
                JobType.SCRIPT_GENERATION,
                EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING))
            .map(j -> j.getId())
            .orElse(null);
    return new ScriptResponse(
        projectId,
        project.getStatus(),
        activeJob,
        properties.wordsPerMinute(),
        properties.targetWords(project.getTargetDurationSeconds()),
        project.getTargetDurationSeconds(),
        verified,
        current == null ? null : ScriptResponse.Version.from(current, properties),
        versions.stream().map(ScriptResponse.VersionSummary::from).toList(),
        refs);
  }

  public ScriptResponse.Version getVersion(UUID projectId, int versionNumber) {
    requireProject(projectId);
    return ScriptResponse.Version.from(requireVersion(projectId, versionNumber), properties);
  }

  /**
   * Saves hand edits. A hand-edited draft is updated in place; AI output and approved versions are
   * preserved and a new version is created instead.
   */
  @Transactional
  public ScriptResponse.Version update(UUID projectId, UpdateScriptRequest request) {
    VideoProject project = requireProject(projectId);
    Script current = requireCurrent(projectId);
    ConflictException.requireVersion(request.version(), current.getVersion(), "Script");
    project.reviseScript();

    Set<UUID> known =
        facts.findByProjectIdOrderBySortOrderAsc(projectId).stream()
            .map(ResearchFact::getId)
            .collect(Collectors.toSet());
    List<ScriptSection> sections =
        request.sections().stream()
            .map(
                s ->
                    new ScriptSection(
                        s.kind(),
                        s.heading().strip(),
                        s.narration().strip(),
                        s.factIds() == null
                            ? List.of()
                            : new LinkedHashSet<>(s.factIds())
                                .stream().filter(known::contains).toList()))
            .toList();

    Script saved;
    if (current.isEditableInPlace()) {
      current.revise(request.title(), sections, request.changeNote());
      saved = scripts.saveAndFlush(current);
    } else {
      saved =
          scripts.saveAndFlush(
              new Script(
                  projectId,
                  current.getVersionNumber() + 1,
                  ScriptOrigin.EDITED,
                  request.title(),
                  sections,
                  current.getVersionNumber(),
                  request.changeNote(),
                  null,
                  Map.of()));
    }
    return ScriptResponse.Version.from(saved, properties);
  }

  @Transactional
  public ScriptResponse.Version approve(UUID projectId, ApproveScriptRequest request) {
    VideoProject project = requireProject(projectId);
    Script current = requireCurrent(projectId);
    ConflictException.requireVersion(request.version(), current.getVersion(), "Script");
    project.approveScript();
    current.approve(clock.instant());
    return ScriptResponse.Version.from(scripts.saveAndFlush(current), properties);
  }

  /** Brings an older version back as a new, unapproved version. */
  @Transactional
  public ScriptResponse.Version restore(UUID projectId, int versionNumber) {
    VideoProject project = requireProject(projectId);
    Script source = requireVersion(projectId, versionNumber);
    Script current = requireCurrent(projectId);
    if (source.getId().equals(current.getId())) {
      throw new ConflictException("Version %d is already the current version".formatted(versionNumber));
    }
    project.reviseScript();
    Script restored =
        new Script(
            projectId,
            current.getVersionNumber() + 1,
            ScriptOrigin.RESTORED,
            source.getTitle(),
            source.getSections(),
            versionNumber,
            "Restored from version " + versionNumber,
            null,
            Map.of());
    return ScriptResponse.Version.from(scripts.saveAndFlush(restored), properties);
  }

  // ---------------------------------------------------------------- used by ScriptJobHandler

  /** Inputs for a run. Also re-enters SCRIPT_GENERATING when a failed job is retried by hand. */
  @Transactional
  public RunInput beginRun(UUID projectId) {
    VideoProject project = requireProject(projectId);
    if (project.getStatus() != ProjectStatus.SCRIPT_GENERATING) {
      try {
        project.startScript();
      } catch (ConflictException e) {
        throw new NonRetryableException("Project has moved on: " + e.getMessage());
      }
    }
    List<FactInput> verified =
        verifiedFacts(projectId).stream()
            .map(f -> new FactInput(f.getId(), f.getClaim(), f.getExplanation()))
            .toList();
    String channelName = channels.findById(project.getChannelId()).map(Channel::getName).orElse("");
    Script current = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId).orElse(null);
    return new RunInput(
        project.getTitle(),
        project.getAudienceLevel().name(),
        project.getLanguage(),
        channelName,
        properties.targetWords(project.getTargetDurationSeconds()),
        properties.wordsPerMinute(),
        project.getResearchSummary(),
        project.getResearchOutline(),
        verified,
        current == null
            ? null
            : new CurrentScript(current.getVersionNumber(), current.getTitle(), current.getSections()));
  }

  /** Stores a whole AI-written script as the next version. Safe to call again for the same job. */
  @Transactional
  public SavedScript saveGenerated(
      UUID projectId,
      UUID jobId,
      ScriptDraft draft,
      Map<String, UUID> refs,
      String changeNote,
      Map<String, Object> metadata) {
    var already = alreadySaved(projectId, jobId);
    if (already != null) {
      return already;
    }
    int dropped = 0;
    List<ScriptSection> sections = new ArrayList<>();
    for (ScriptDraft.Section s : draft.sections()) {
      Resolved r = resolve(s.factRefs(), refs);
      dropped += r.dropped();
      sections.add(new ScriptSection(s.kind(), s.heading().strip(), s.narration().strip(), r.ids()));
    }
    Script previous = scripts.findFirstByProjectIdOrderByVersionNumberDesc(projectId).orElse(null);
    Script script =
        new Script(
            projectId,
            previous == null ? 1 : previous.getVersionNumber() + 1,
            ScriptOrigin.GENERATED,
            draft.title(),
            sections,
            previous == null ? null : previous.getVersionNumber(),
            changeNote,
            jobId,
            metadata);
    return finish(projectId, scripts.saveAndFlush(script), dropped);
  }

  /** Copies the current version with one section replaced. Safe to call again for the same job. */
  @Transactional
  public SavedScript saveSection(
      UUID projectId,
      UUID jobId,
      int sectionIndex,
      ScriptSectionDraft draft,
      Map<String, UUID> refs,
      String changeNote,
      Map<String, Object> metadata) {
    var already = alreadySaved(projectId, jobId);
    if (already != null) {
      return already;
    }
    Script current =
        scripts
            .findFirstByProjectIdOrderByVersionNumberDesc(projectId)
            .orElseThrow(() -> new NonRetryableException("The script no longer exists"));
    List<ScriptSection> sections = new ArrayList<>(current.getSections());
    if (sectionIndex >= sections.size()) {
      throw new NonRetryableException("Section %d no longer exists".formatted(sectionIndex + 1));
    }
    Resolved r = resolve(draft.factRefs(), refs);
    sections.set(
        sectionIndex,
        new ScriptSection(
            sections.get(sectionIndex).kind(),
            draft.heading().strip(),
            draft.narration().strip(),
            r.ids()));
    Script script =
        new Script(
            projectId,
            current.getVersionNumber() + 1,
            ScriptOrigin.SECTION_REGENERATED,
            current.getTitle(),
            sections,
            current.getVersionNumber(),
            changeNote,
            jobId,
            metadata);
    return finish(projectId, scripts.saveAndFlush(script), r.dropped());
  }

  /** A script job that did not succeed must not leave the project stuck in SCRIPT_GENERATING. */
  @EventListener
  @Transactional
  public void onJobFinished(JobFinishedEvent event) {
    if (event.type() != JobType.SCRIPT_GENERATION
        || event.status() == JobStatus.SUCCEEDED
        || event.projectId() == null) {
      return;
    }
    projects
        .findById(event.projectId())
        .ifPresent(
            p -> {
              ProjectStatus fallback =
                  scripts
                      .findFirstByProjectIdOrderByVersionNumberDesc(p.getId())
                      .map(
                          s ->
                              s.isApproved()
                                  ? ProjectStatus.SCRIPT_APPROVED
                                  : ProjectStatus.SCRIPT_REVIEW)
                      .orElse(ProjectStatus.RESEARCH_READY);
              p.abandonScript(fallback);
            });
  }

  // ---------------------------------------------------------------- types & helpers

  public record FactInput(UUID id, String claim, String explanation) {}

  public record CurrentScript(int versionNumber, String title, List<ScriptSection> sections) {}

  public record RunInput(
      String title,
      String audience,
      String language,
      String channelName,
      int targetWords,
      int wordsPerMinute,
      String researchSummary,
      List<String> outline,
      List<FactInput> facts,
      CurrentScript current) {}

  /**
   * @param droppedRefs fact ids the AI cited that it was not given
   */
  public record SavedScript(int versionNumber, int wordCount, int sections, int droppedRefs) {}

  private record Resolved(List<UUID> ids, int dropped) {}

  private SavedScript alreadySaved(UUID projectId, UUID jobId) {
    if (jobId == null) {
      return null;
    }
    return scripts
        .findFirstByGenerationJobId(jobId)
        .map(s -> finish(projectId, s, 0))
        .orElse(null);
  }

  private SavedScript finish(UUID projectId, Script script, int dropped) {
    requireProject(projectId).completeScript();
    return new SavedScript(
        script.getVersionNumber(), script.getWordCount(), script.getSections().size(), dropped);
  }

  /** Maps "F1"-style refs to fact ids; refs the AI was not given are dropped, never guessed. */
  private static Resolved resolve(List<String> factRefs, Map<String, UUID> refs) {
    Set<UUID> ids = new LinkedHashSet<>();
    int dropped = 0;
    for (String ref : factRefs) {
      UUID id = refs.get(ref.strip().toUpperCase());
      if (id == null) {
        log.warn("Script cites unknown fact '{}'; dropping the reference", ref);
        dropped++;
      } else {
        ids.add(id);
      }
    }
    return new Resolved(List.copyOf(ids), dropped);
  }

  /** "F1".."Fn" for the verified facts, in research order. */
  public static Map<String, UUID> factRefs(List<FactInput> facts) {
    Map<String, UUID> refs = new LinkedHashMap<>();
    for (int i = 0; i < facts.size(); i++) {
      refs.put("F" + (i + 1), facts.get(i).id());
    }
    return refs;
  }

  private List<ResearchFact> verifiedFacts(UUID projectId) {
    return facts.findByProjectIdOrderBySortOrderAsc(projectId).stream()
        .filter(f -> f.getVerificationStatus() == VerificationStatus.VERIFIED)
        .toList();
  }

  private Script requireCurrent(UUID projectId) {
    return scripts
        .findFirstByProjectIdOrderByVersionNumberDesc(projectId)
        .orElseThrow(() -> new ResourceNotFoundException("Script for project", projectId));
  }

  private Script requireVersion(UUID projectId, int versionNumber) {
    return scripts
        .findByProjectIdAndVersionNumber(projectId, versionNumber)
        .orElseThrow(
            () ->
                new ResourceNotFoundException(
                    "Script version %d of project".formatted(versionNumber), projectId));
  }

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }
}
