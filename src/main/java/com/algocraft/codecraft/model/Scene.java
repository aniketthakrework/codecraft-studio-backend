package com.algocraft.codecraft.model;

import com.algocraft.codecraft.model.enums.SceneStatus;
import com.algocraft.codecraft.model.enums.VisualType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One scene of the video: a slice of the approved script's narration plus what is shown while it
 * is spoken. Duration is estimated from the narration until real audio exists.
 */
@Entity
@Table(name = "scenes")
public class Scene extends BaseEntity {

  private static final int MIN_SECONDS = 2;

  @Column(name = "project_id", nullable = false)
  private UUID projectId;

  /** The script version the scene was planned from. */
  @Column(name = "script_id", nullable = false)
  private UUID scriptId;

  @Column(name = "sequence_number", nullable = false)
  private int sequenceNumber;

  /** 0-based script section the narration came from, when known. */
  @Column(name = "section_index")
  private Integer sectionIndex;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false, columnDefinition = "text")
  private String narration;

  @Column(name = "duration_seconds", nullable = false)
  private int durationSeconds;

  @Enumerated(EnumType.STRING)
  @Column(name = "visual_type", nullable = false, length = 20)
  private VisualType visualType;

  @Column(name = "visual_prompt", nullable = false, columnDefinition = "text")
  private String visualPrompt;

  @Column(name = "code_snippet", columnDefinition = "text")
  private String codeSnippet;

  @Column(name = "code_language", length = 30)
  private String codeLanguage;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "required_assets", nullable = false, columnDefinition = "jsonb")
  private List<String> requiredAssets = new ArrayList<>();

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private SceneStatus status = SceneStatus.PLANNED;

  @Column(nullable = false)
  private boolean edited;

  @Column(name = "generation_job_id")
  private UUID generationJobId;

  protected Scene() {}

  public Scene(
      UUID projectId,
      UUID scriptId,
      int sequenceNumber,
      Integer sectionIndex,
      String narration,
      Visual visual,
      UUID generationJobId,
      int wordsPerMinute) {
    this.projectId = projectId;
    this.scriptId = scriptId;
    this.sequenceNumber = sequenceNumber;
    this.sectionIndex = sectionIndex;
    this.generationJobId = generationJobId;
    setNarration(narration, wordsPerMinute);
    applyVisual(visual);
  }

  /** What is on screen. {@code codeSnippet}/{@code codeLanguage} only matter for code demos. */
  public record Visual(
      String title,
      VisualType type,
      String prompt,
      String codeSnippet,
      String codeLanguage,
      List<String> requiredAssets) {}

  /** A person changed the scene. */
  public void edit(String narration, Visual visual, int wordsPerMinute) {
    setNarration(narration, wordsPerMinute);
    applyVisual(visual);
    this.edited = true;
  }

  /** The AI re-planned the visuals; the narration is kept. */
  public void replanVisual(Visual visual, UUID jobId) {
    applyVisual(visual);
    this.generationJobId = jobId;
  }

  public void moveTo(int sequenceNumber) {
    this.sequenceNumber = sequenceNumber;
  }

  public int wordCount() {
    return Script.countWords(narration);
  }

  private void setNarration(String narration, int wordsPerMinute) {
    this.narration = narration.strip();
    this.durationSeconds =
        Math.max(MIN_SECONDS, Math.round(Script.countWords(this.narration) * 60f / wordsPerMinute));
  }

  private void applyVisual(Visual v) {
    this.title = v.title().strip();
    this.visualType = v.type();
    this.visualPrompt = v.prompt().strip();
    this.codeSnippet = blankToNull(v.codeSnippet());
    this.codeLanguage = this.codeSnippet == null ? null : blankToNull(v.codeLanguage());
    this.requiredAssets =
        v.requiredAssets() == null
            ? new ArrayList<>()
            : new ArrayList<>(
                v.requiredAssets().stream().map(String::strip).filter(s -> !s.isEmpty()).toList());
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  public UUID getProjectId() {
    return projectId;
  }

  public UUID getScriptId() {
    return scriptId;
  }

  public int getSequenceNumber() {
    return sequenceNumber;
  }

  public Integer getSectionIndex() {
    return sectionIndex;
  }

  public String getTitle() {
    return title;
  }

  public String getNarration() {
    return narration;
  }

  public int getDurationSeconds() {
    return durationSeconds;
  }

  public VisualType getVisualType() {
    return visualType;
  }

  public String getVisualPrompt() {
    return visualPrompt;
  }

  public String getCodeSnippet() {
    return codeSnippet;
  }

  public String getCodeLanguage() {
    return codeLanguage;
  }

  public List<String> getRequiredAssets() {
    return List.copyOf(requiredAssets);
  }

  public SceneStatus getStatus() {
    return status;
  }

  public boolean isEdited() {
    return edited;
  }

  public UUID getGenerationJobId() {
    return generationJobId;
  }
}
