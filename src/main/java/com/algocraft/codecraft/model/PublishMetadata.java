package com.algocraft.codecraft.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * YouTube metadata of a project. The description holds only the body; chapters, sources and
 * hashtags are appended when the full description is assembled.
 */
@Entity
@Table(name = "publish_metadata")
public class PublishMetadata extends BaseEntity {

  @Column(name = "project_id", nullable = false, unique = true)
  private UUID projectId;

  @Column(nullable = false, length = 100)
  private String title;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "title_options", nullable = false, columnDefinition = "jsonb")
  private List<String> titleOptions = new ArrayList<>();

  @Column(nullable = false, columnDefinition = "text")
  private String description;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private List<String> tags = new ArrayList<>();

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private List<String> hashtags = new ArrayList<>();

  @Column(name = "include_chapters", nullable = false)
  private boolean includeChapters = true;

  @Column(name = "include_sources", nullable = false)
  private boolean includeSources = true;

  @Column(nullable = false)
  private boolean edited;

  @Column(name = "generation_job_id")
  private UUID generationJobId;

  protected PublishMetadata() {}

  public PublishMetadata(UUID projectId) {
    this.projectId = projectId;
  }

  /** Fresh AI output; the first title option becomes the title. */
  public void applyGenerated(
      List<String> titleOptions, String description, List<String> tags, List<String> hashtags, UUID jobId) {
    this.titleOptions = new ArrayList<>(titleOptions);
    this.title = titleOptions.getFirst();
    this.description = description.strip();
    this.tags = new ArrayList<>(tags);
    this.hashtags = new ArrayList<>(hashtags);
    this.generationJobId = jobId;
    this.edited = false;
  }

  public void edit(
      String title,
      String description,
      List<String> tags,
      List<String> hashtags,
      boolean includeChapters,
      boolean includeSources) {
    this.title = title.strip();
    this.description = description.strip();
    this.tags = new ArrayList<>(tags);
    this.hashtags = new ArrayList<>(hashtags);
    this.includeChapters = includeChapters;
    this.includeSources = includeSources;
    this.edited = true;
  }

  public UUID getProjectId() {
    return projectId;
  }

  public String getTitle() {
    return title;
  }

  public List<String> getTitleOptions() {
    return List.copyOf(titleOptions);
  }

  public String getDescription() {
    return description;
  }

  public List<String> getTags() {
    return List.copyOf(tags);
  }

  public List<String> getHashtags() {
    return List.copyOf(hashtags);
  }

  public boolean isIncludeChapters() {
    return includeChapters;
  }

  public boolean isIncludeSources() {
    return includeSources;
  }

  public boolean isEdited() {
    return edited;
  }

  public UUID getGenerationJobId() {
    return generationJobId;
  }
}
