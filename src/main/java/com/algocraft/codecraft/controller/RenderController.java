package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.dto.response.RenderResponse;
import com.algocraft.codecraft.service.RenderService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Rendering the final video, previewing it and approving it (PLAN.md production APIs). */
@Tag(name = "Render")
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class RenderController {

  private final RenderService service;

  public RenderController(RenderService service) {
    this.service = service;
  }

  /** Starts a render; poll the job at {@code /api/v1/jobs/{id}}. */
  @PostMapping("/render")
  public ResponseEntity<JobResponse> render(
      @PathVariable UUID projectId,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    JobResponse job = service.request(projectId, idempotencyKey);
    var location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/jobs/{id}")
            .buildAndExpand(job.id())
            .toUri();
    return ResponseEntity.accepted().location(location).body(job);
  }

  /** Readiness checklist and the current video (stream it from {@code video.url}). */
  @GetMapping({"/render", "/preview"})
  public RenderResponse get(@PathVariable UUID projectId) {
    return service.get(projectId);
  }

  /** Approves the rendered video after review. */
  @PostMapping("/approve")
  public ProjectResponse approve(@PathVariable UUID projectId) {
    return service.approve(projectId);
  }
}
