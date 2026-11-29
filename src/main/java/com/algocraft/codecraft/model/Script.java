package com.algocraft.codecraft.model;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.ScriptOrigin;
import com.algocraft.codecraft.model.enums.ScriptStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One version of a project's script. The newest version is the current one. AI output and approved
 * content are never overwritten: changing them creates a new version, and only a hand-edited draft
 * is updated in place.
 */
@Entity
@Table(name = "scripts")
public class Script extends BaseEntity {

  private static final Pattern WORD = Pattern.compile("\\S+");

  @Column(name = "project_id", nullable = false)
  private UUID projectId;

  @Column(name = "version_number", nullable = false)
  private int versionNumber;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ScriptStatus status = ScriptStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ScriptOrigin origin;

  @Column(nullable = false, length = 300)
  private String title;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private List<ScriptSection> sections = new ArrayList<>();

  @Column(name = "word_count", nullable = false)
  private int wordCount;

  @Column(name = "based_on_version")
  private Integer basedOnVersion;

  @Column(name = "change_note", columnDefinition = "text")
  private String changeNote;

  @Column(name = "generation_job_id")
  private UUID generationJobId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "generation_metadata", nullable = false, columnDefinition = "jsonb")
  private Map<String, Object> generationMetadata = new HashMap<>();

  @Column(name = "approved_at")
  private Instant approvedAt;

  protected Script() {}

  public Script(
      UUID projectId,
      int versionNumber,
      ScriptOrigin origin,
      String title,
      List<ScriptSection> sections,
      Integer basedOnVersion,
      String changeNote,
      UUID generationJobId,
      Map<String, Object> generationMetadata) {
    this.projectId = projectId;
    this.versionNumber = versionNumber;
    this.origin = origin;
    this.basedOnVersion = basedOnVersion;
    this.generationJobId = generationJobId;
    if (generationMetadata != null) {
      this.generationMetadata = new HashMap<>(generationMetadata);
    }
    applyContent(title, sections, changeNote);
  }

  /** A hand-edited draft is the only kind of version changed in place. */
  public boolean isEditableInPlace() {
    return origin == ScriptOrigin.EDITED && status == ScriptStatus.DRAFT;
  }

  public void revise(String title, List<ScriptSection> sections, String changeNote) {
    if (!isEditableInPlace()) {
      throw new IllegalStateException("Version " + versionNumber + " must not be changed in place");
    }
    applyContent(title, sections, changeNote);
  }

  public void approve(Instant now) {
    if (status == ScriptStatus.APPROVED) {
      throw new ConflictException("Version %d is already approved".formatted(versionNumber));
    }
    status = ScriptStatus.APPROVED;
    approvedAt = now;
  }

  public boolean isApproved() {
    return status == ScriptStatus.APPROVED;
  }

  private void applyContent(String title, List<ScriptSection> sections, String changeNote) {
    if (sections == null || sections.isEmpty()) {
      throw new IllegalArgumentException("A script needs at least one section");
    }
    this.title = title.strip();
    this.sections = new ArrayList<>(sections);
    this.wordCount = sections.stream().mapToInt(ScriptSection::wordCount).sum();
    this.changeNote = changeNote == null || changeNote.isBlank() ? null : changeNote.strip();
  }

  /** Spoken words: whitespace-separated tokens. */
  public static int countWords(String text) {
    if (text == null || text.isBlank()) {
      return 0;
    }
    return (int) WORD.matcher(text).results().count();
  }

  public UUID getProjectId() {
    return projectId;
  }

  public int getVersionNumber() {
    return versionNumber;
  }

  public ScriptStatus getStatus() {
    return status;
  }

  public ScriptOrigin getOrigin() {
    return origin;
  }

  public String getTitle() {
    return title;
  }

  public List<ScriptSection> getSections() {
    return List.copyOf(sections);
  }

  public int getWordCount() {
    return wordCount;
  }

  public Integer getBasedOnVersion() {
    return basedOnVersion;
  }

  public String getChangeNote() {
    return changeNote;
  }

  public UUID getGenerationJobId() {
    return generationJobId;
  }

  public Map<String, Object> getGenerationMetadata() {
    return Map.copyOf(generationMetadata);
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }
}
