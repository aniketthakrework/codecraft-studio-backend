package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.CreateTopicRequest;
import com.algocraft.codecraft.dto.request.GenerateTopicsRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.PageResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.dto.response.TopicResponse;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import com.algocraft.codecraft.model.enums.TopicStatus;
import com.algocraft.codecraft.service.TopicService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Topics")
@RestController
@RequestMapping("/api/v1/topics")
public class TopicController {

  private final TopicService service;

  public TopicController(TopicService service) {
    this.service = service;
  }

  /** Queues AI topic generation. Poll the returned job; its result lists the created topic ids. */
  @PostMapping("/generate")
  public ResponseEntity<JobResponse> generate(
      @Valid @RequestBody GenerateTopicsRequest request,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    JobResponse job = service.requestGeneration(request, idempotencyKey);
    var location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/jobs/{id}")
            .buildAndExpand(job.id())
            .toUri();
    return ResponseEntity.accepted().location(location).body(job);
  }

  @GetMapping
  public PageResponse<TopicResponse> list(
      @RequestParam(required = false) TopicCategory category,
      @RequestParam(required = false) AudienceLevel difficulty,
      @RequestParam(required = false) TopicStatus status,
      @RequestParam(name = "q", required = false) String query,
      @PageableDefault(size = 24, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return service.list(category, difficulty, status, query, pageable);
  }

  @GetMapping("/{id}")
  public TopicResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping
  public ResponseEntity<TopicResponse> create(@Valid @RequestBody CreateTopicRequest request) {
    TopicResponse created = service.create(request);
    var location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  /**
   * Creates a DRAFT project from the topic and marks the topic SELECTED. Without {@code channelId}
   * the default channel is used. No request body, so any client can call it.
   */
  @PostMapping("/{id}/select")
  public ResponseEntity<ProjectResponse> select(
      @PathVariable UUID id, @RequestParam(required = false) UUID channelId) {
    ProjectResponse project = service.select(id, channelId);
    var location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/projects/{id}")
            .buildAndExpand(project.id())
            .toUri();
    return ResponseEntity.created(location).body(project);
  }

  @PostMapping("/{id}/archive")
  public TopicResponse archive(@PathVariable UUID id) {
    return service.archive(id);
  }

  @PostMapping("/{id}/restore")
  public TopicResponse restore(@PathVariable UUID id) {
    return service.restore(id);
  }
}
