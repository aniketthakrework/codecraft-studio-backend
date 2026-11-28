package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.CreateProjectRequest;
import com.algocraft.codecraft.dto.request.UpdateProjectRequest;
import com.algocraft.codecraft.dto.response.PageResponse;
import com.algocraft.codecraft.dto.response.ProjectResponse;
import com.algocraft.codecraft.model.enums.ProjectStatus;
import com.algocraft.codecraft.service.VideoProjectService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Projects")
@RestController
@RequestMapping("/api/v1/projects")
public class VideoProjectController {

  private final VideoProjectService service;

  public VideoProjectController(VideoProjectService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<ProjectResponse> create(@Valid @RequestBody CreateProjectRequest request) {
    ProjectResponse created = service.create(request);
    var location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping
  public PageResponse<ProjectResponse> list(
      @RequestParam(required = false) ProjectStatus status,
      @RequestParam(required = false) UUID channelId,
      @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return service.list(status, channelId, pageable);
  }

  @GetMapping("/{id}")
  public ProjectResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public ProjectResponse update(
      @PathVariable UUID id, @Valid @RequestBody UpdateProjectRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
