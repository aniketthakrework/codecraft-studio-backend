package com.algocraft.codecraft.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import com.algocraft.codecraft.model.enums.TopicSource;
import com.algocraft.codecraft.model.enums.TopicStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class TopicTest {

  @Test
  void normalizesTitlesForDuplicateDetection() {
    assertThat(Topic.normalize("  How Java's HashMap Works — Internally! "))
        .isEqualTo("how java s hashmap works internally");
    assertThat(Topic.normalize("How Java HashMap Works Internally"))
        .isEqualTo(Topic.normalize("how java hashmap works internally?"));
  }

  @Test
  void selectingMovesIdeaToSelected() {
    Topic topic = topic();
    topic.select();
    assertThat(topic.getStatus()).isEqualTo(TopicStatus.SELECTED);
  }

  @Test
  void cannotSelectTwice() {
    Topic topic = topic();
    topic.select();
    assertThatThrownBy(topic::select).isInstanceOf(ConflictException.class);
  }

  @Test
  void cannotArchiveSelectedTopic() {
    Topic topic = topic();
    topic.select();
    assertThatThrownBy(topic::archive).isInstanceOf(ConflictException.class);
  }

  @Test
  void archivedTopicCanBeRestoredButNotSelected() {
    Topic topic = topic();
    topic.archive();
    assertThatThrownBy(topic::select).isInstanceOf(ConflictException.class);

    topic.restore();
    assertThat(topic.getStatus()).isEqualTo(TopicStatus.IDEA);
  }

  @Test
  void releaseReturnsSelectedTopicToIdeas() {
    Topic topic = topic();
    topic.select();
    topic.release();
    assertThat(topic.getStatus()).isEqualTo(TopicStatus.IDEA);
  }

  private static Topic topic() {
    return new Topic(
        "How Java HashMap Works Internally",
        "hook",
        "why",
        List.of("a", "b"),
        TopicCategory.PROGRAMMING_FUNDAMENTALS,
        AudienceLevel.JUNIOR,
        TopicSource.AI,
        null);
  }
}
