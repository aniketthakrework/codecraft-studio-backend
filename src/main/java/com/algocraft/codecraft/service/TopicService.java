package com.algocraft.codecraft.service;

import com.algocraft.codecraft.dto.ai.TopicIdeas;
import com.algocraft.codecraft.dto.request.CreateProjectRequest;
import com.algocraft.codecraft.dto.request.CreateTopicRequest;
import com.algocraft.codecraft.dto.request.GenerateTopicsRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.PageResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.dto.response.TopicResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Topic;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.model.enums.TopicCategory;
import com.algocraft.codecraft.model.enums.TopicSource;
import com.algocraft.codecraft.model.enums.TopicStatus;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.TopicRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TopicService {

  private final TopicRepository topics;
  private final ChannelRepository channels;
  private final VideoProjectService projects;
  private final WorkflowJobService jobs;

  public TopicService(
      TopicRepository topics,
      ChannelRepository channels,
      VideoProjectService projects,
      WorkflowJobService jobs) {
    this.topics = topics;
    this.channels = channels;
    this.projects = projects;
    this.jobs = jobs;
  }

  public PageResponse<TopicResponse> list(
      TopicCategory category,
      AudienceLevel difficulty,
      TopicStatus status,
      String query,
      Pageable pageable) {
    Specification<Topic> spec =
        (root, q, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (category != null) {
            predicates.add(cb.equal(root.get("category"), category));
          }
          if (difficulty != null) {
            predicates.add(cb.equal(root.get("difficultyLevel"), difficulty));
          }
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (query != null && !query.isBlank()) {
            String like = "%" + query.strip().toLowerCase(Locale.ROOT) + "%";
            predicates.add(
                cb.or(
                    cb.like(cb.lower(root.get("title")), like),
                    cb.like(cb.lower(root.get("description")), like)));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };
    return PageResponse.of(topics.findAll(spec, pageable), TopicResponse::from);
  }

  public TopicResponse get(UUID id) {
    return TopicResponse.from(require(id));
  }

  @Transactional
  public TopicResponse create(CreateTopicRequest request) {
    if (topics.existsByNormalizedTitle(Topic.normalize(request.title()))) {
      throw new ConflictException("A topic with this title already exists");
    }
    Topic topic =
        new Topic(
            request.title(),
            request.description(),
            request.rationale(),
            request.keyPoints(),
            request.category(),
            request.difficultyLevel(),
            TopicSource.MANUAL,
            null);
    return TopicResponse.from(topics.saveAndFlush(topic));
  }

  /** Queues an AI generation job; the job saves the ideas when it finishes. */
  @Transactional // must not inherit the class-level readOnly: enqueue() would join it and fail
  public JobResponse requestGeneration(GenerateTopicsRequest request, String idempotencyKey) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("count", request.countOrDefault());
    if (request.category() != null) {
      payload.put("category", request.category().name());
    }
    if (request.audienceLevel() != null) {
      payload.put("audienceLevel", request.audienceLevel().name());
    }
    if (request.focus() != null && !request.focus().isBlank()) {
      payload.put("focus", request.focus().strip());
    }
    return jobs.enqueue(JobType.TOPIC_GENERATION, null, payload, idempotencyKey);
  }

  /**
   * Turns a topic into a DRAFT project (title, audience from the topic) and marks it SELECTED.
   * Both happen in one transaction.
   */
  @Transactional
  public ProjectResponse select(UUID id, UUID channelId) {
    Topic topic = require(id);
    topic.select();
    UUID channel = channelId != null ? channelId : defaultChannel().getId();
    return projects.create(
        new CreateProjectRequest(
            channel, topic.getId(), topic.getTitle(), null, null, null, topic.getDifficultyLevel(), null));
  }

  @Transactional
  public TopicResponse archive(UUID id) {
    Topic topic = require(id);
    topic.archive();
    return TopicResponse.from(topics.saveAndFlush(topic));
  }

  @Transactional
  public TopicResponse restore(UUID id) {
    Topic topic = require(id);
    topic.restore();
    return TopicResponse.from(topics.saveAndFlush(topic));
  }

  // ---- used by TopicGenerationJobHandler ----

  public List<String> recentTitles(int limit) {
    return topics.findRecentTitles(limit);
  }

  public String defaultChannelName() {
    return channels.findFirstByOrderByCreatedAtAsc().map(Channel::getName).orElse("the channel");
  }

  /**
   * Stores generated ideas, skipping any whose normalised title already exists or repeats within
   * the batch. Safe to call again for the same ideas (a retried job creates nothing twice).
   */
  @Transactional
  public SaveResult saveGenerated(List<TopicIdeas.Idea> ideas, UUID jobId) {
    Map<String, TopicIdeas.Idea> unique = new LinkedHashMap<>();
    for (TopicIdeas.Idea idea : ideas) {
      unique.putIfAbsent(Topic.normalize(idea.title()), idea);
    }
    Set<String> existing =
        unique.isEmpty()
            ? Set.of()
            : new HashSet<>(topics.findExistingNormalizedTitles(unique.keySet()));

    List<UUID> created = new ArrayList<>();
    unique.forEach(
        (key, idea) -> {
          if (!existing.contains(key)) {
            Topic topic =
                new Topic(
                    idea.title(),
                    idea.hook(),
                    idea.rationale(),
                    idea.keyPoints(),
                    idea.category(),
                    idea.difficulty(),
                    TopicSource.AI,
                    jobId);
            created.add(topics.save(topic).getId());
          }
        });
    topics.flush();
    return new SaveResult(created, ideas.size() - created.size());
  }

  /**
   * @param createdIds topics stored by this call
   * @param skipped ideas dropped as duplicates
   */
  public record SaveResult(List<UUID> createdIds, int skipped) {}

  private Channel defaultChannel() {
    return channels
        .findFirstByOrderByCreatedAtAsc()
        .orElseThrow(() -> new ConflictException("Create a channel before selecting a topic"));
  }

  private Topic require(UUID id) {
    return topics.findById(id).orElseThrow(() -> new ResourceNotFoundException("Topic", id));
  }
}
