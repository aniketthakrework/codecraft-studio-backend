package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.ai.AiTextService;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import com.algocraft.codecraft.service.ai.PromptTemplateService;
import com.algocraft.codecraft.service.ai.RenderedPrompt;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Smallest possible end-to-end AI job: prompt template → provider → schema-validated JSON → usage
 * record. Use it to confirm a new key, model or price configuration before real generation.
 */
@Component
public class AiHealthCheckJobHandler implements JobHandler {

  static final String OPERATION = "ai.health-check";

  static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "status", Map.of("type", "string", "enum", List.of("ok")),
                  "message", Map.of("type", "string")),
          "required", List.of("status", "message"),
          "additionalProperties", false);

  private final PromptTemplateService prompts;
  private final AiTextService ai;

  public AiHealthCheckJobHandler(PromptTemplateService prompts, AiTextService ai) {
    this.prompts = prompts;
    this.ai = ai;
  }

  @Override
  public JobType type() {
    return JobType.AI_HEALTH_CHECK;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    context.progress(10, "Rendering prompt");
    Object channelName = context.payload().getOrDefault("channelName", "Algo Craft by Aniket");
    RenderedPrompt prompt = prompts.render(OPERATION, Map.of("channelName", channelName));

    context.progress(30, "Waiting for the AI provider");
    var result =
        ai.generate(
            new AiRequest<>(
                OPERATION,
                prompt,
                "health_check",
                SCHEMA,
                Reply.class,
                context.projectId(),
                context.jobId()));

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("status", result.value().status());
    out.put("message", result.value().message());
    out.putAll(result.metadata());
    return out;
  }

  record Reply(@NotBlank @Pattern(regexp = "ok") String status, @NotBlank String message) {}
}
