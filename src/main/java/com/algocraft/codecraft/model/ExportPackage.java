package com.algocraft.codecraft.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A folder in {@code WORKSPACE_PATH/exports/} with everything needed for a manual YouTube upload. */
@Entity
@Table(name = "export_packages")
public class ExportPackage extends BaseEntity {

  public record ExportFile(String name, long size) {}

  @Column(name = "project_id", nullable = false)
  private UUID projectId;

  /** Relative to the workspace root, with forward slashes. */
  @Column(nullable = false, length = 500)
  private String folder;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private List<ExportFile> files = new ArrayList<>();

  @Column(name = "generation_job_id")
  private UUID generationJobId;

  protected ExportPackage() {}

  public ExportPackage(UUID projectId, String folder, List<ExportFile> files, UUID generationJobId) {
    this.projectId = projectId;
    this.folder = folder;
    this.files = new ArrayList<>(files);
    this.generationJobId = generationJobId;
  }

  public boolean contains(String name) {
    return files.stream().anyMatch(f -> f.name().equals(name));
  }

  public UUID getProjectId() {
    return projectId;
  }

  public String getFolder() {
    return folder;
  }

  public List<ExportFile> getFiles() {
    return List.copyOf(files);
  }

  public UUID getGenerationJobId() {
    return generationJobId;
  }
}
