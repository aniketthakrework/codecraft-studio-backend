package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.GenerateVisualsRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.VisualsResponse;
import com.algocraft.codecraft.service.VisualService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Scene visuals (PNG frames) for a project. */
@Tag(name = "Visuals")
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class VisualController {

  private final VisualService service;

  public VisualController(VisualService service) {
    this.service = service;
  }

  /** Draws visuals for scenes without up-to-date frames (all with {@code force}); body optional. */
  @PostMapping("/assets/generate")
  public ResponseEntity<JobResponse> generate(
      @PathVariable UUID projectId,
      @Valid @RequestBody(required = false) GenerateVisualsRequest request,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    return accepted(service.request(projectId, request, idempotencyKey));
  }

  @GetMapping("/visuals")
  public VisualsResponse get(@PathVariable UUID projectId) {
    return service.get(projectId);
  }

  /** Redraws one scene's visual. */
  @PostMapping("/scenes/{sceneId}/visual")
  public ResponseEntity<JobResponse> regenerateScene(
      @PathVariable UUID projectId,
      @PathVariable UUID sceneId,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return accepted(
        service.request(projectId, new GenerateVisualsRequest(List.of(sceneId), true), idempotencyKey));
  }

  private static ResponseEntity<JobResponse> accepted(JobResponse job) {
    var location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/jobs/{id}")
            .buildAndExpand(job.id())
            .toUri();
    return ResponseEntity.accepted().location(location).body(job);
  }
}
