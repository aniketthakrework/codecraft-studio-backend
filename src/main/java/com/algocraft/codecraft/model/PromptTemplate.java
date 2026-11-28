package com.algocraft.codecraft.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * A versioned prompt. Not a {@link BaseEntity}: its {@code version} is the prompt revision, not an
 * optimistic-lock counter. New revisions are added as new rows; old ones stay for traceability.
 */
@Entity
@Table(name = "prompt_templates")
public class PromptTemplate {

  @Id private UUID id;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(nullable = false)
  private int version;

  @Column(columnDefinition = "text")
  private String description;

  @Column(name = "system_prompt", nullable = false, columnDefinition = "text")
  private String systemPrompt;

  @Column(name = "user_template", nullable = false, columnDefinition = "text")
  private String userTemplate;

  @Column(nullable = false)
  private boolean active;

  protected PromptTemplate() {}

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public int getVersion() {
    return version;
  }

  public String getDescription() {
    return description;
  }

  public String getSystemPrompt() {
    return systemPrompt;
  }

  public String getUserTemplate() {
    return userTemplate;
  }

  public boolean isActive() {
    return active;
  }
}
