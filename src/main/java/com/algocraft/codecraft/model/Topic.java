package com.algocraft.codecraft.model;

import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import com.algocraft.codecraft.model.enums.TopicStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** A video topic idea. Generation, selection and research APIs arrive in Milestone 2. */
@Entity
@Table(name = "topics")
public class Topic extends BaseEntity {

  @Column(nullable = false)
  private String title;

  @Column(columnDefinition = "text")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(length = 50)
  private TopicCategory category;

  @Enumerated(EnumType.STRING)
  @Column(name = "difficulty_level", length = 30)
  private AudienceLevel difficultyLevel;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private TopicStatus status = TopicStatus.IDEA;

  protected Topic() {}

  public Topic(
      String title, String description, TopicCategory category, AudienceLevel difficultyLevel) {
    this.title = title;
    this.description = description;
    this.category = category;
    this.difficultyLevel = difficultyLevel;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public TopicCategory getCategory() {
    return category;
  }

  public AudienceLevel getDifficultyLevel() {
    return difficultyLevel;
  }

  public TopicStatus getStatus() {
    return status;
  }
}
