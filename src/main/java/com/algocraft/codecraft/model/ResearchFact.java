package com.algocraft.codecraft.model;

import com.algocraft.codecraft.model.enums.FactConfidence;
import com.algocraft.codecraft.model.enums.VerificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * One technical claim for the video. With a source it is a sourced fact; without one it is the AI's
 * own explanation. Either way it stays PENDING until a person verifies or rejects it.
 */
@Entity
@Table(name = "research_facts")
public class ResearchFact extends BaseEntity {

  @Column(name = "project_id", nullable = false)
  private UUID projectId;

  @Column(name = "source_id")
  private UUID sourceId;

  @Column(nullable = false, columnDefinition = "text")
  private String claim;

  @Column(columnDefinition = "text")
  private String explanation;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private FactConfidence confidence;

  @Enumerated(EnumType.STRING)
  @Column(name = "verification_status", nullable = false, length = 20)
  private VerificationStatus verificationStatus = VerificationStatus.PENDING;

  @Column(name = "reviewer_note", columnDefinition = "text")
  private String reviewerNote;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  @Column(name = "generation_job_id")
  private UUID generationJobId;

  protected ResearchFact() {}

  public ResearchFact(
      UUID projectId,
      UUID sourceId,
      String claim,
      String explanation,
      FactConfidence confidence,
      int sortOrder,
      UUID generationJobId) {
    this.projectId = projectId;
    this.sourceId = sourceId;
    this.claim = claim;
    this.explanation = explanation;
    this.confidence = confidence;
    this.sortOrder = sortOrder;
    this.generationJobId = generationJobId;
  }

  public void review(VerificationStatus status, String note) {
    this.verificationStatus = status;
    this.reviewerNote = note == null || note.isBlank() ? null : note.strip();
  }

  public boolean isReviewed() {
    return verificationStatus != VerificationStatus.PENDING;
  }

  public void moveTo(int sortOrder) {
    this.sortOrder = sortOrder;
  }

  public UUID getProjectId() {
    return projectId;
  }

  public UUID getSourceId() {
    return sourceId;
  }

  public String getClaim() {
    return claim;
  }

  public String getExplanation() {
    return explanation;
  }

  public FactConfidence getConfidence() {
    return confidence;
  }

  public VerificationStatus getVerificationStatus() {
    return verificationStatus;
  }

  public String getReviewerNote() {
    return reviewerNote;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public UUID getGenerationJobId() {
    return generationJobId;
  }
}
