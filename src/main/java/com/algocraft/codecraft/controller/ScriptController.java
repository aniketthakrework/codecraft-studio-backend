package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.ApproveScriptRequest;
import com.algocraft.codecraft.dto.request.GenerateScriptRequest;
import com.algocraft.codecraft.dto.request.UpdateScriptRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ScriptResponse;
import com.algocraft.codecraft.service.ScriptService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** A project's script: generate it from verified facts, edit, approve and browse versions. */
@Tag(name = "Script")
@RestController
@RequestMapping("/api/v1/projects/{projectId}/script")
public class ScriptController {

  private final ScriptService service;

  public ScriptController(ScriptService service) {
    this.service = service;
  }

  /** Writes a new script version from the project's verified facts (body optional). */
  @PostMapping("/generate")
  public ResponseEntity<JobResponse> generate(
      @PathVariable UUID projectId,
      @Valid @RequestBody(required = false) GenerateScriptRequest request,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    return accepted(service.requestGeneration(projectId, request, idempotencyKey));
  }

  /**
   * Same as generate; with {@code sectionIndex} only that section of the current version is
   * rewritten. Either way the result is a new version.
   */
  @PostMapping("/regenerate")
  public ResponseEntity<JobResponse> regenerate(
      @PathVariable UUID projectId,
      @Valid @RequestBody(required = false) GenerateScriptRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return accepted(service.requestGeneration(projectId, request, idempotencyKey));
  }

  @GetMapping
  public ScriptResponse get(@PathVariable UUID projectId) {
    return service.get(projectId);
  }

  /** Saves hand edits to the current version (AI output and approved versions are kept). */
  @PutMapping
  public ScriptResponse.Version update(
      @PathVariable UUID projectId, @Valid @RequestBody UpdateScriptRequest request) {
    return service.update(projectId, request);
  }

  @PostMapping("/approve")
  public ScriptResponse.Version approve(
      @PathVariable UUID projectId, @Valid @RequestBody ApproveScriptRequest request) {
    return service.approve(projectId, request);
  }

  @GetMapping("/versions/{versionNumber}")
  public ScriptResponse.Version version(
      @PathVariable UUID projectId, @PathVariable int versionNumber) {
    return service.getVersion(projectId, versionNumber);
  }

  /** Copies an older version to a new current version. */
  @PostMapping("/versions/{versionNumber}/restore")
  public ScriptResponse.Version restore(
      @PathVariable UUID projectId, @PathVariable int versionNumber) {
    return service.restore(projectId, versionNumber);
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
