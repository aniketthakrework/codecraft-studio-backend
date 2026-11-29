package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.ai.ResearchBrief;
import com.algocraft.codecraft.dto.ai.ResearchPlan;
import com.algocraft.codecraft.dto.request.AddSourceRequest;
import com.algocraft.codecraft.dto.request.ReviewFactRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ResearchResponse;
import com.algocraft.codecraft.exception.BadRequestException;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.ResearchFact;
import com.algocraft.codecraft.model.ResearchSource;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.LinkStatus;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.SourceOrigin;
import com.algocraft.codecraft.model.enums.SourceType;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.ResearchFactRepository;
import com.algocraft.codecraft.repository.ResearchSourceRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import com.algocraft.codecraft.repository.WorkflowJobRepository;
import com.algocraft.codecraft.service.job.JobFinishedEvent;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import com.algocraft.codecraft.service.research.SourcePolicy;
import com.algocraft.codecraft.service.research.WebPageFetcher.FetchedPage;
import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grounded research for a project: which pages to read, what they say, and which claims a person
 * has verified. The {@code ResearchJobHandler} drives a run; this service owns the data and rules.
 */
@Service
@Transactional(readOnly = true)
public class ResearchService {

  private static final Logger log = LoggerFactory.getLogger(ResearchService.class);

  private final VideoProjectRepository projects;
  private final ResearchSourceRepository sources;
  private final ResearchFactRepository facts;
  private final ChannelRepository channels;
  private final WorkflowJobRepository jobRepository;
  private final WorkflowJobService jobs;
  private final SourcePolicy policy;
  private final Clock clock;

  public ResearchService(
      VideoProjectRepository projects,
      ResearchSourceRepository sources,
      ResearchFactRepository facts,
      ChannelRepository channels,
      WorkflowJobRepository jobRepository,
      WorkflowJobService jobs,
      SourcePolicy policy,
      Clock clock) {
    this.projects = projects;
    this.sources = sources;
    this.facts = facts;
    this.channels = channels;
    this.jobRepository = jobRepository;
    this.jobs = jobs;
    this.policy = policy;
    this.clock = clock;
  }

  // ---------------------------------------------------------------- API

  /** Marks the project RESEARCHING and queues the job. A repeated idempotency key returns the same job. */
  @Transactional
  public JobResponse requestResearch(UUID projectId, String idempotencyKey) {
    if (idempotencyKey != null) {
      var existing = jobRepository.findByIdempotencyKey(idempotencyKey);
      if (existing.isPresent()) {
        return JobResponse.from(existing.get());
      }
    }
    VideoProject project = requireProject(projectId);
    project.startResearch();
    return jobs.enqueue(JobType.RESEARCH_GENERATION, projectId, Map.of(), idempotencyKey);
  }

  public ResearchResponse get(UUID projectId) {
    VideoProject project = requireProject(projectId);
    List<ResearchSource> sourceList = sources.findByProjectIdOrderByCreatedAtAsc(projectId);
    List<ResearchFact> factList = facts.findByProjectIdOrderBySortOrderAsc(projectId);
    Map<UUID, Long> factsPerSource =
        factList.stream()
            .filter(f -> f.getSourceId() != null)
            .collect(Collectors.groupingBy(ResearchFact::getSourceId, Collectors.counting()));
    UUID activeJob =
        jobRepository
            .findFirstByProjectIdAndJobTypeAndStatusInOrderByCreatedAtDesc(
                projectId,
                JobType.RESEARCH_GENERATION,
                EnumSet.of(JobStatus.QUEUED, JobStatus.RUNNING))
            .map(j -> j.getId())
            .orElse(null);
    var counts =
        new ResearchResponse.Counts(
            count(factList, f -> f.getVerificationStatus() == VerificationStatus.PENDING),
            count(factList, f -> f.getVerificationStatus() == VerificationStatus.VERIFIED),
            count(factList, f -> f.getVerificationStatus() == VerificationStatus.REJECTED),
            count(factList, f -> f.getSourceId() != null),
            count(factList, f -> f.getSourceId() == null));
    return new ResearchResponse(
        projectId,
        project.getStatus(),
        project.getResearchSummary(),
        project.getResearchOutline(),
        project.getResearchCompletedAt(),
        activeJob,
        counts,
        sourceList.stream()
            .map(s -> ResearchResponse.Source.from(s, factsPerSource.getOrDefault(s.getId(), 0L)))
            .toList(),
        factList.stream().map(ResearchResponse.Fact::from).toList());
  }

  @Transactional
  public ResearchResponse.Source addSource(UUID projectId, AddSourceRequest request) {
    requireProject(projectId);
    URI uri = SourcePolicy.parse(request.url());
    if (uri == null) {
      throw new BadRequestException("URL must be an http(s) address");
    }
    if (sources.findByProjectIdAndUrl(projectId, uri.toString()).isPresent()) {
      throw new ConflictException("This source is already in the project's research");
    }
    ResearchSource source =
        new ResearchSource(
            projectId,
            uri.toString(),
            blankToNull(request.title()),
            Objects.requireNonNullElse(request.sourceType(), SourceType.ARTICLE),
            SourceOrigin.MANUAL,
            blankToNull(request.reason()));
    return ResearchResponse.Source.from(sources.saveAndFlush(source), 0);
  }

  /** Sources backing verified facts cannot be removed; other facts lose their citation. */
  @Transactional
  public void deleteSource(UUID projectId, UUID sourceId) {
    ResearchSource source =
        sources
            .findByIdAndProjectId(sourceId, projectId)
            .orElseThrow(() -> new ResourceNotFoundException("Source", sourceId));
    if (facts.existsBySourceIdAndVerificationStatusNot(sourceId, VerificationStatus.PENDING)) {
      throw new ConflictException(
          "This source backs facts you already reviewed; reset those facts to pending first");
    }
    sources.delete(source);
  }

  @Transactional
  public ResearchResponse.Fact reviewFact(UUID projectId, UUID factId, ReviewFactRequest request) {
    ResearchFact fact =
        facts
            .findByIdAndProjectId(factId, projectId)
            .orElseThrow(() -> new ResourceNotFoundException("Fact", factId));
    fact.review(request.status(), request.note());
    return ResearchResponse.Fact.from(facts.saveAndFlush(fact));
  }

  // ---------------------------------------------------------------- used by ResearchJobHandler

  /** Inputs for a run. Also re-enters RESEARCHING when a failed job is retried by hand. */
  @Transactional
  public RunInput beginRun(UUID projectId) {
    VideoProject project = requireProject(projectId);
    if (project.getStatus() != ProjectStatus.RESEARCHING) {
      try {
        project.startResearch();
      } catch (ConflictException e) {
        throw new NonRetryableException("Project has moved on: " + e.getMessage());
      }
    }
    List<String> keyPoints =
        project.getTopic() == null ? List.of() : project.getTopic().getKeyPoints();
    String channelName = channels.findById(project.getChannelId()).map(Channel::getName).orElse("");
    List<String> existingUrls =
        sources.findByProjectIdOrderByCreatedAtAsc(projectId).stream()
            .map(ResearchSource::getUrl)
            .toList();
    return new RunInput(
        project.getTitle(),
        project.getAudienceLevel().name(),
        keyPoints,
        channelName,
        existingUrls);
  }

  /**
   * Adds AI-proposed pages that pass the allow-list (others are recorded as BLOCKED so the editor
   * can see what was refused) and returns every source of the project to be (re)read.
   */
  @Transactional
  public List<ResearchSource> addProposedSources(
      UUID projectId, List<ResearchPlan.Candidate> candidates, int limit) {
    int added = 0;
    for (ResearchPlan.Candidate c : candidates) {
      URI uri = SourcePolicy.parse(c.url());
      if (uri == null || sources.findByProjectIdAndUrl(projectId, uri.toString()).isPresent()) {
        continue;
      }
      boolean allowed = policy.isAllowedForAi(uri);
      if (allowed && added >= limit) {
        continue;
      }
      ResearchSource source =
          new ResearchSource(
              projectId, uri.toString(), c.title(), c.sourceType(), SourceOrigin.AI, c.reason());
      if (!allowed) {
        source.recordFetch(LinkStatus.BLOCKED, null, null, null, clock.instant());
      } else {
        added++;
      }
      sources.save(source);
    }
    sources.flush();
    return sources.findByProjectIdOrderByCreatedAtAsc(projectId).stream()
        .filter(s -> s.getLinkStatus() != LinkStatus.BLOCKED)
        .toList();
  }

  @Transactional
  public ResearchSource recordFetch(UUID sourceId, FetchedPage page, int maxStoredChars) {
    ResearchSource source =
        sources.findById(sourceId).orElseThrow(() -> new ResourceNotFoundException("Source", sourceId));
    String excerpt =
        page.ok() && page.text() != null
            ? page.text().substring(0, Math.min(page.text().length(), maxStoredChars))
            : null;
    source.recordFetch(
        page.ok() ? LinkStatus.OK : LinkStatus.BROKEN,
        page.httpStatus(),
        page.title(),
        excerpt,
        clock.instant());
    return sources.saveAndFlush(source);
  }

  /**
   * Replaces unreviewed facts with the new brief; facts already verified or rejected are kept and
   * stay first. {@code refs} maps the prompt's source ids ("S1") to source rows.
   */
  @Transactional
  public SavedBrief saveBrief(
      UUID projectId, UUID jobId, ResearchBrief brief, Map<String, UUID> refs) {
    facts.deletePending(projectId);
    List<ResearchFact> kept = facts.findByProjectIdOrderBySortOrderAsc(projectId);
    for (int i = 0; i < kept.size(); i++) {
      kept.get(i).moveTo(i);
    }
    int order = kept.size();
    int sourced = 0;
    List<ResearchFact> created = new ArrayList<>();
    for (ResearchBrief.Fact f : brief.facts()) {
      UUID sourceId = f.sourceRef() == null ? null : refs.get(f.sourceRef().strip().toUpperCase());
      if (f.sourceRef() != null && sourceId == null) {
        log.warn("Fact cites unknown source '{}'; storing it as an AI explanation", f.sourceRef());
      }
      if (sourceId != null) {
        sourced++;
      }
      created.add(
          new ResearchFact(
              projectId, sourceId, f.claim(), f.explanation(), f.confidence(), order++, jobId));
    }
    facts.saveAll(created);
    VideoProject project = requireProject(projectId);
    project.completeResearch(brief.summary(), brief.outline(), clock.instant());
    return new SavedBrief(created.size(), sourced, kept.size());
  }

  /** A research job that did not succeed must not leave the project stuck in RESEARCHING. */
  @EventListener
  @Transactional
  public void onJobFinished(JobFinishedEvent event) {
    if (event.type() != JobType.RESEARCH_GENERATION
        || event.status() == JobStatus.SUCCEEDED
        || event.projectId() == null) {
      return;
    }
    projects.findById(event.projectId()).ifPresent(VideoProject::abandonResearch);
  }

  // ---------------------------------------------------------------- types & helpers

  public record RunInput(
      String title,
      String audience,
      List<String> keyPoints,
      String channelName,
      List<String> existingUrls) {}

  /**
   * @param created new facts from this run
   * @param sourced how many of them cite a page
   * @param kept previously reviewed facts preserved
   */
  public record SavedBrief(int created, int sourced, int kept) {}

  private VideoProject requireProject(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

  private static <T> int count(List<T> items, java.util.function.Predicate<T> test) {
    return (int) items.stream().filter(test).count();
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }
}
