package com.algocraft.codecraft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.dto.ai.TopicIdeas;
import com.algocraft.codecraft.dto.request.CreateProjectRequest;
import com.algocraft.codecraft.exception.ConflictException;
import com.algocraft.codecraft.model.Channel;
import com.algocraft.codecraft.model.Topic;
import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import com.algocraft.codecraft.model.enums.TopicSource;
import com.algocraft.codecraft.repository.ChannelRepository;
import com.algocraft.codecraft.repository.TopicRepository;
import com.algocraft.codecraft.service.job.WorkflowJobService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TopicServiceTest {

  @Mock TopicRepository topics;
  @Mock ChannelRepository channels;
  @Mock VideoProjectService projects;
  @Mock WorkflowJobService jobs;
  @InjectMocks TopicService service;

  @Test
  void savesOnlyIdeasThatAreNewAndNotRepeatedInTheBatch() {
    when(topics.findExistingNormalizedTitles(anyCollection()))
        .thenReturn(List.of("how java hashmap works internally"));
    when(topics.save(any(Topic.class)))
        .thenAnswer(
            inv -> {
              Topic t = inv.getArgument(0);
              ReflectionTestUtils.setField(t, "id", UUID.randomUUID());
              return t;
            });

    var result =
        service.saveGenerated(
            List.of(
                idea("How Java HashMap Works Internally"), // already stored
                idea("The Transactional Outbox Pattern"),
                idea("the transactional outbox pattern!"), // repeat within batch
                idea("Refactoring a God Class")),
            UUID.randomUUID());

    assertThat(result.createdIds()).hasSize(2);
    assertThat(result.skipped()).isEqualTo(2);
    ArgumentCaptor<Topic> saved = ArgumentCaptor.forClass(Topic.class);
    verify(topics, times(2)).save(saved.capture());
    assertThat(saved.getAllValues())
        .extracting(Topic::getTitle)
        .containsExactly("The Transactional Outbox Pattern", "Refactoring a God Class");
    assertThat(saved.getAllValues()).allMatch(t -> t.getSource() == TopicSource.AI);
  }

  @Test
  void selectCreatesProjectOnDefaultChannelWithTopicAudience() {
    Topic topic = topic("How Java HashMap Works Internally");
    UUID topicId = UUID.randomUUID();
    ReflectionTestUtils.setField(topic, "id", topicId);
    Channel channel = new Channel("Algo Craft", null, null, null, "en");
    UUID channelId = UUID.randomUUID();
    ReflectionTestUtils.setField(channel, "id", channelId);
    when(topics.findById(topicId)).thenReturn(Optional.of(topic));
    when(channels.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(channel));

    service.select(topicId, null);

    ArgumentCaptor<CreateProjectRequest> request = ArgumentCaptor.forClass(CreateProjectRequest.class);
    verify(projects).create(request.capture());
    assertThat(request.getValue().channelId()).isEqualTo(channelId);
    assertThat(request.getValue().topicId()).isEqualTo(topicId);
    assertThat(request.getValue().title()).isEqualTo("How Java HashMap Works Internally");
    assertThat(request.getValue().audienceLevel()).isEqualTo(AudienceLevel.JUNIOR);
  }

  @Test
  void selectingArchivedTopicFailsBeforeCreatingProject() {
    Topic topic = topic("Old idea");
    topic.archive();
    UUID id = UUID.randomUUID();
    when(topics.findById(id)).thenReturn(Optional.of(topic));

    assertThatThrownBy(() -> service.select(id, null)).isInstanceOf(ConflictException.class);
    verify(projects, never()).create(any());
  }

  private static TopicIdeas.Idea idea(String title) {
    return new TopicIdeas.Idea(
        title,
        "hook",
        "rationale",
        List.of("point one", "point two"),
        TopicCategory.PROGRAMMING_FUNDAMENTALS,
        AudienceLevel.JUNIOR);
  }

  private static Topic topic(String title) {
    TopicIdeas.Idea i = idea(title);
    return new Topic(
        i.title(), i.hook(), i.rationale(), i.keyPoints(), i.category(), i.difficulty(),
        TopicSource.AI, null);
  }
}
