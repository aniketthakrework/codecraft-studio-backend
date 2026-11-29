package com.algocraft.codecraft.model;

import com.algocraft.codecraft.model.enums.LinkStatus;
import com.algocraft.codecraft.model.enums.SourceOrigin;
import com.algocraft.codecraft.model.enums.SourceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A web page used (or proposed) as evidence for a project's research. */
@Entity
@Table(name = "research_sources")
public class ResearchSource extends BaseEntity {

  @Column(name = "project_id", nullable = false)
  private UUID projectId;

  @Column(nullable = false, length = 2000)
  private String url;

  @Column(length = 500)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_type", nullable = false, length = 30)
  private SourceType sourceType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private SourceOrigin origin;

  @Column(columnDefinition = "text")
  private String reason;

  @Enumerated(EnumType.STRING)
  @Column(name = "link_status", nullable = false, length = 20)
  private LinkStatus linkStatus = LinkStatus.UNCHECKED;

  @Column(name = "http_status")
  private Integer httpStatus;

  /** Extracted page text (truncated); what the AI was allowed to cite. */
  @Column(name = "content_excerpt", columnDefinition = "text")
  private String contentExcerpt;

  @Column(name = "fetched_at")
  private Instant fetchedAt;

  protected ResearchSource() {}

  public ResearchSource(
      UUID projectId,
      String url,
      String title,
      SourceType sourceType,
      SourceOrigin origin,
      String reason) {
    this.projectId = projectId;
    this.url = url;
    this.title = title;
    this.sourceType = sourceType;
    this.origin = origin;
    this.reason = reason;
  }

  public void recordFetch(
      LinkStatus status, Integer httpStatus, String fetchedTitle, String excerpt, Instant now) {
    this.linkStatus = status;
    this.httpStatus = httpStatus;
    if (fetchedTitle != null && !fetchedTitle.isBlank() && (title == null || title.isBlank())) {
      this.title = truncate(fetchedTitle, 500);
    }
    this.contentExcerpt = excerpt;
    this.fetchedAt = now;
  }

  public boolean isUsable() {
    return linkStatus == LinkStatus.OK && contentExcerpt != null && !contentExcerpt.isBlank();
  }

  private static String truncate(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }

  public UUID getProjectId() {
    return projectId;
  }

  public String getUrl() {
    return url;
  }

  public String getTitle() {
    return title;
  }

  public SourceType getSourceType() {
    return sourceType;
  }

  public SourceOrigin getOrigin() {
    return origin;
  }

  public String getReason() {
    return reason;
  }

  public LinkStatus getLinkStatus() {
    return linkStatus;
  }

  public Integer getHttpStatus() {
    return httpStatus;
  }

  public String getContentExcerpt() {
    return contentExcerpt;
  }

  public Instant getFetchedAt() {
    return fetchedAt;
  }
}
