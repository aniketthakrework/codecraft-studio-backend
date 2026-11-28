package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.dto.ai.TopicIdeas;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.TopicService;
import com.algocraft.codecraft.service.TopicService.SaveResult;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import com.algocraft.codecraft.service.ai.RenderedPrompt;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Asks the AI for topic ideas and stores the ones that are not duplicates. */
@Component
public class TopicGenerationJobHandler implements JobHandler {

  static final String OPERATION = "topic.generate";
  /** How many existing titles are shown to the model so it avoids repeats. */
  static final int EXISTING_TITLES_IN_PROMPT = 150;

  private final TopicService topics;
  private final PromptTemplateService prompts;
  private final AiTextService ai;

  public TopicGenerationJobHandler(
      TopicService topics, PromptTemplateService prompts, AiTextService ai) {
    this.topics = topics;
    this.prompts = prompts;
    this.ai = ai;
  }

  @Override
  public JobType type() {
    return JobType.TOPIC_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    Map<String, Object> payload = context.payload();
    int count = ((Number) payload.getOrDefault("count", 6)).intValue();

    context.progress(10, "Collecting existing topics");
    List<String> existing = topics.recentTitles(EXISTING_TITLES_IN_PROMPT);
    RenderedPrompt prompt =
        prompts.render(
            OPERATION,
            Map.of(
                "channelName", topics.defaultChannelName(),
                "count", count,
                "category", describe(payload.get("category"), "any — mix across categories"),
                "audience", describe(payload.get("audienceLevel"), "any — mix of levels"),
                "focus", describe(payload.get("focus"), "none — choose what the channel needs most"),
                "existingTitles",
                    existing.isEmpty() ? "(none yet)" : "- " + String.join("\n- ", existing)));

    context.progress(25, "Generating ideas");
    var result =
        ai.generate(
            new AiRequest<>(
                OPERATION,
                prompt,
                "topic_ideas",
                TopicIdeas.SCHEMA,
                TopicIdeas.class,
                null,
                context.jobId()));

    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }

    context.progress(85, "Saving new ideas");
    List<TopicIdeas.Idea> ideas = result.value().topics().stream().limit(count).toList();
    SaveResult saved = topics.saveGenerated(ideas, context.jobId());

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("requested", count);
    out.put("created", saved.createdIds().size());
    out.put("skippedDuplicates", saved.skipped());
    out.put("topicIds", saved.createdIds().stream().map(Object::toString).toList());
    out.putAll(result.metadata());
    return out;
  }

  private static String describe(Object value, String fallback) {
    return value == null || value.toString().isBlank() ? fallback : value.toString();
  }
}
