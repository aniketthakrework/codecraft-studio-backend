package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.enums.ProjectStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The export package: what it needs, and the latest one.
 *
 * @param latest the newest package, or null
 */
public record ExportResponse(
    UUID projectId,
    ProjectStatus projectStatus,
    UUID activeJobId,
    boolean ready,
    String blockedReason,
    List<RenderResponse.Check> checklist,
    Package latest) {

  /**
   * @param folder absolute path on this computer (open it to upload the files)
   */
  public record Package(UUID id, String folder, List<File> files, Instant createdAt) {}

  /**
   * @param url download link for this file
   */
  public record File(String name, long size, String url) {}
}
