package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.GenerateScenesRequest;
import com.algocraft.codecraft.dto.request.ReorderScenesRequest;
import com.algocraft.codecraft.dto.request.UpdateSceneRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ScenesResponse;
import com.algocraft.codecraft.service.SceneService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** A project's scenes: plan them from the approved script, edit, reorder, re-plan one. */
@Tag(name = "Scenes")
@RestController
@RequestMapping("/api/v1/projects/{projectId}/scenes")
public class SceneController {

  private final SceneService service;

  public SceneController(SceneService service) {
    this.service = service;
  }

  /** Plans all scenes from the approved script, replacing existing ones (body optional). */
  @PostMapping("/generate")
  public ResponseEntity<JobResponse> generate(
      @PathVariable UUID projectId,
      @Valid @RequestBody(required = false) GenerateScenesRequest request,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    return accepted(service.requestPlan(projectId, request, idempotencyKey));
  }

  @GetMapping
  public ScenesResponse get(@PathVariable UUID projectId) {
    return service.get(projectId);
  }

  /** New order of every scene. */
  @PutMapping("/order")
  public ScenesResponse reorder(
      @PathVariable UUID projectId, @Valid @RequestBody ReorderScenesRequest request) {
    return service.reorder(projectId, request);
  }

  @PutMapping("/{sceneId}")
  public ScenesResponse.SceneView update(
      @PathVariable UUID projectId,
      @PathVariable UUID sceneId,
      @Valid @RequestBody UpdateSceneRequest request) {
    return service.update(projectId, sceneId, request);
  }

  @DeleteMapping("/{sceneId}")
  public ResponseEntity<Void> delete(@PathVariable UUID projectId, @PathVariable UUID sceneId) {
    service.delete(projectId, sceneId);
    return ResponseEntity.noContent().build();
  }

  /** Re-plans one scene's visuals with the AI; the narration is kept (body optional). */
  @PostMapping("/{sceneId}/regenerate")
  public ResponseEntity<JobResponse> regenerate(
      @PathVariable UUID projectId,
      @PathVariable UUID sceneId,
      @Valid @RequestBody(required = false) GenerateScenesRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return accepted(service.requestReplan(projectId, sceneId, request, idempotencyKey));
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
