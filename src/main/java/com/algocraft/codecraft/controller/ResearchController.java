package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.AddSourceRequest;
import com.algocraft.codecraft.dto.request.ReviewFactRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ResearchResponse;
import com.algocraft.codecraft.service.ResearchService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Grounded research for a project: run it, inspect it, curate sources and review facts. */
@Tag(name = "Research")
@RestController
@RequestMapping("/api/v1/projects/{projectId}/research")
public class ResearchController {

  private final ResearchService service;

  public ResearchController(ResearchService service) {
    this.service = service;
  }

  /** Starts (or re-runs) research. Unreviewed facts are replaced; reviewed ones are kept. */
  @PostMapping
  public ResponseEntity<JobResponse> start(
      @PathVariable UUID projectId,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    JobResponse job = service.requestResearch(projectId, idempotencyKey);
    var location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/jobs/{id}")
            .buildAndExpand(job.id())
            .toUri();
    return ResponseEntity.accepted().location(location).body(job);
  }

  @GetMapping
  public ResearchResponse get(@PathVariable UUID projectId) {
    return service.get(projectId);
  }

  /** Adds a page for the next run to read. */
  @PostMapping("/sources")
  public ResponseEntity<ResearchResponse.Source> addSource(
      @PathVariable UUID projectId, @Valid @RequestBody AddSourceRequest request) {
    return ResponseEntity.status(201).body(service.addSource(projectId, request));
  }

  @DeleteMapping("/sources/{sourceId}")
  public ResponseEntity<Void> deleteSource(@PathVariable UUID projectId, @PathVariable UUID sourceId) {
    service.deleteSource(projectId, sourceId);
    return ResponseEntity.noContent().build();
  }

  @PatchMapping("/facts/{factId}")
  public ResearchResponse.Fact reviewFact(
      @PathVariable UUID projectId,
      @PathVariable UUID factId,
      @Valid @RequestBody ReviewFactRequest request) {
    return service.reviewFact(projectId, factId, request);
  }
}
