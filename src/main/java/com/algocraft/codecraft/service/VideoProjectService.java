package com.algocraft.codecraft.service;

import com.algocraft.codecraft.config.CodecraftProperties;
import com.algocraft.codecraft.dto.request.CreateProjectRequest;
import com.algocraft.codecraft.dto.request.UpdateProjectRequest;
import com.algocraft.codecraft.dto.response.PageResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.exception.ResourceNotFoundException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Topic;
import com.algocraft.codecraft.model.VideoProject;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.model.enums.VideoFormat;
import com.algocraft.codecraft.model.enums.VisualStyle;
import com.algocraft.codecraft.repository.TopicRepository;
import com.algocraft.codecraft.repository.VideoProjectRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VideoProjectService {

  private final VideoProjectRepository projects;
  private final TopicRepository topics;
  private final ChannelService channels;
  private final CodecraftProperties properties;

  public VideoProjectService(
      VideoProjectRepository projects,
      TopicRepository topics,
      ChannelService channels,
      CodecraftProperties properties) {
    this.projects = projects;
    this.topics = topics;
    this.channels = channels;
    this.properties = properties;
  }

  @Transactional
  public ProjectResponse create(CreateProjectRequest request) {
    Channel channel = channels.require(request.channelId());
    VideoProject project =
        new VideoProject(
            channel,
            resolveTopic(request.topicId()),
            request.title().strip(),
            Objects.requireNonNullElse(request.videoFormat(), VideoFormat.LONG_FORM),
            Objects.requireNonNullElse(
                request.targetDurationSeconds(),
                properties.videoDefaults().targetDurationSeconds()),
            Objects.requireNonNullElse(request.language(), channel.getDefaultLanguage()),
            Objects.requireNonNullElse(request.audienceLevel(), AudienceLevel.INTERMEDIATE),
            Objects.requireNonNullElse(request.visualStyle(), VisualStyle.MIXED));
    return ProjectResponse.from(projects.saveAndFlush(project));
  }

  public PageResponse<ProjectResponse> list(
      ProjectStatus status, UUID channelId, Pageable pageable) {
    Specification<VideoProject> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (channelId != null) {
            predicates.add(cb.equal(root.get("channel").get("id"), channelId));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };
    return PageResponse.of(projects.findAll(spec, pageable), ProjectResponse::from);
  }

  public ProjectResponse get(UUID id) {
    return ProjectResponse.from(require(id));
  }

  @Transactional
  public ProjectResponse update(UUID id, UpdateProjectRequest request) {
    VideoProject project = require(id);
    ConflictException.requireVersion(request.version(), project.getVersion(), "Project");
    project.updateDetails(
        resolveTopic(request.topicId()),
        request.title().strip(),
        request.videoFormat(),
        request.targetDurationSeconds(),
        request.language(),
        request.audienceLevel(),
        request.visualStyle());
    return ProjectResponse.from(projects.saveAndFlush(project));
  }

  @Transactional
  public void delete(UUID id) {
    VideoProject project = require(id);
    project.assertDeletable();
    UUID topicId = project.getTopicId();
    projects.delete(project);
    // Give the topic back to the idea pool unless another project still uses it.
    if (topicId != null && !projects.existsByTopic_IdAndIdNot(topicId, id)) {
      topics.findById(topicId).ifPresent(Topic::release);
    }
  }

  private VideoProject require(UUID id) {
    return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
  }

  private Topic resolveTopic(UUID topicId) {
    if (topicId == null) {
      return null;
    }
    return topics
        .findById(topicId)
        .orElseThrow(() -> new ResourceNotFoundException("Topic", topicId));
  }
}
