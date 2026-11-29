package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.dto.ai.YouTubeMetadata;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.PublishingService;
import com.algocraft.codecraft.service.PublishingService.PromptInput;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Writes YouTube titles, description, tags and hashtags from the approved script and research. */
@Component
public class MetadataJobHandler implements JobHandler {

  static final String OPERATION = "publish.metadata";

  private final PublishingService publishing;
  private final PromptTemplateService prompts;
  private final AiTextService ai;

  public MetadataJobHandler(PublishingService publishing, PromptTemplateService prompts, AiTextService ai) {
    this.publishing = publishing;
    this.prompts = prompts;
    this.ai = ai;
  }

  @Override
  public JobType type() {
    return JobType.METADATA_GENERATION;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    if (context.projectId() == null) {
      throw new NonRetryableException("Metadata job has no project");
    }
    context.progress(10, "Reading the script");
    PromptInput in = publishing.promptInput(context.projectId());
    context.progress(30, "Writing title, description and tags");
    var result =
        ai.generate(
            new AiRequest<>(
                OPERATION,
                prompts.render(
                    OPERATION,
                    Map.of(
                        "channelName", in.channelName(),
                        "title", in.title(),
                        "audience", in.audience(),
                        "minutes", in.minutes(),
                        "summary", in.summary().isBlank() ? "(none)" : in.summary(),
                        "sections", "- " + String.join("\n- ", in.sections()),
                        "facts", in.facts().isEmpty() ? "(none)" : "- " + String.join("\n- ", in.facts()))),
                "youtube_metadata",
                YouTubeMetadata.SCHEMA,
                YouTubeMetadata.class,
                context.projectId(),
                context.jobId()));
    if (context.isCancelRequested()) {
      return Map.of("cancelled", true);
    }
    publishing.saveGenerated(context.projectId(), context.jobId(), result.value());
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("titles", result.value().titles().size());
    out.put("tags", result.value().tags().size());
    out.put("ai", new HashMap<>(result.metadata()));
    return out;
  }
}
