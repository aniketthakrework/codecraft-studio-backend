package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.response.AiUsageResponse;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.ai.AiUsageService;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "AI")
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

  private final WorkflowJobService jobs;
  private final AiUsageService usage;

  public AiController(WorkflowJobService jobs, AiUsageService usage) {
    this.jobs = jobs;
    this.usage = usage;
  }

  /** Queues a tiny round-trip to the configured provider. Poll the returned job for the result. */
  @PostMapping("/health-check")
  public ResponseEntity<JobResponse> healthCheck() {
    JobResponse job = jobs.enqueue(JobType.AI_HEALTH_CHECK, null, Map.of(), null);
    var location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/jobs/{id}")
            .buildAndExpand(job.id())
            .toUri();
    return ResponseEntity.accepted().location(location).body(job);
  }

  /** This month's AI spend, budget and per-operation breakdown. */
  @GetMapping("/usage")
  public AiUsageResponse usage() {
    return usage.currentMonth();
  }
}
