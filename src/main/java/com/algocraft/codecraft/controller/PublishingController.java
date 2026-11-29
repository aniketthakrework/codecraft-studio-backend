package com.algocraft.codecraft.controller;

import com.algocraft.codecraft.dto.request.UpdateMetadataRequest;
import com.algocraft.codecraft.dto.response.ExportResponse;
import com.algocraft.codecraft.dto.response.JobResponse;
import com.algocraft.codecraft.dto.response.MetadataResponse;
import com.algocraft.codecraft.service.ExportService;
import com.algocraft.codecraft.service.PublishingService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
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

/** YouTube metadata and the export package (PLAN.md export APIs). */
@Tag(name = "Publishing")
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class PublishingController {

  private final PublishingService publishing;
  private final ExportService exports;

  public PublishingController(PublishingService publishing, ExportService exports) {
    this.publishing = publishing;
    this.exports = exports;
  }

  /** Title options, description body, tags, hashtags, chapters and the assembled description. */
  @GetMapping("/metadata")
  public MetadataResponse metadata(@PathVariable UUID projectId) {
    return publishing.get(projectId);
  }

  /** Writes (or rewrites) the metadata with AI; poll the job. */
  @PostMapping("/metadata/generate")
  public ResponseEntity<JobResponse> generateMetadata(
      @PathVariable UUID projectId,
      @Parameter(description = "Repeat requests with the same key return the same job")
          @RequestHeader(name = "Idempotency-Key", required = false)
          String idempotencyKey) {
    return accepted(publishing.requestGeneration(projectId, idempotencyKey));
  }

  @PutMapping("/metadata")
  public MetadataResponse updateMetadata(
      @PathVariable UUID projectId, @Valid @RequestBody UpdateMetadataRequest request) {
    return publishing.update(projectId, request);
  }

  /** Readiness checklist and the latest export package. */
  @GetMapping("/export")
  public ExportResponse export(@PathVariable UUID projectId) {
    return exports.get(projectId);
  }

  /** Builds a new export package; poll the job. */
  @PostMapping("/export")
  public ResponseEntity<JobResponse> createExport(
      @PathVariable UUID projectId,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return accepted(exports.request(projectId, idempotencyKey));
  }

  /** Downloads one file of the latest package. */
  @GetMapping("/export/files/{name}")
  public ResponseEntity<Resource> exportFile(@PathVariable UUID projectId, @PathVariable String name) {
    Path file = exports.file(projectId, name);
    MediaType type =
        name.endsWith(".srt")
            ? MediaType.parseMediaType("application/x-subrip")
            : MediaTypeFactory.getMediaType(name).orElse(MediaType.APPLICATION_OCTET_STREAM);
    return ResponseEntity.ok()
        .contentType(type)
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
        .body(new FileSystemResource(file));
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
