package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.PageResponse;
import com.algocraft.codecraft.model.enums.JobStatus;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Status of background work. Long-running endpoints return a job; clients poll it here. */
@Tag(name = "Jobs")
@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

  private final WorkflowJobService service;

  public JobController(WorkflowJobService service) {
    this.service = service;
  }

  @GetMapping
  public PageResponse<JobResponse> list(
      @RequestParam(required = false) UUID projectId,
      @RequestParam(required = false) JobStatus status,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return service.list(projectId, status, pageable);
  }

  @GetMapping("/{id}")
  public JobResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping("/{id}/cancel")
  public JobResponse cancel(@PathVariable UUID id) {
    return service.cancel(id);
  }

  @PostMapping("/{id}/retry")
  public JobResponse retry(@PathVariable UUID id) {
    return service.retry(id);
  }
}
