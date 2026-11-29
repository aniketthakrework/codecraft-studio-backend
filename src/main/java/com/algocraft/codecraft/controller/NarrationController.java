package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.GenerateNarrationRequest;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.NarrationResponse;
import com.algocraft.codecraft.service.NarrationService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Scene narration (text-to-speech) for a project. */
@Tag(name = "Narration")
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class NarrationController {

  private final NarrationService service;

  public NarrationController(NarrationService service) {
    this.service = service;
  }

  /** Narrates scenes that have no up-to-date audio (all scenes with {@code force}); body optional. */
  @PostMapping("/voice/generate")
  public ResponseEntity<JobResponse> generate(
      @PathVariable UUID projectId,
      @Valid @RequestBody(required = false) GenerateNarrationRequest request,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    return accepted(service.request(projectId, request, idempotencyKey));
  }

  @GetMapping("/voice")
  public NarrationResponse get(@PathVariable UUID projectId) {
    return service.get(projectId);
  }

  /** Regenerates one scene's narration. */
  @PostMapping("/scenes/{sceneId}/voice")
  public ResponseEntity<JobResponse> regenerateScene(
      @PathVariable UUID projectId,
      @PathVariable UUID sceneId,
      @RequestParam(required = false) UUID voiceProfileId,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return accepted(
        service.request(
            projectId,
            new GenerateNarrationRequest(voiceProfileId, List.of(sceneId), true),
            idempotencyKey));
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
