package com.algocraft.codecraft.service.ai;

import com.algocraft.codecraft.exception.AiProviderException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The single entry point for AI text generation. Checks the budget, calls the configured provider,
 * records usage (even when the output turns out to be unusable — the tokens were still billed),
 * then parses and validates the JSON into a typed record.
 */
@Service
public class AiTextService {

  private final TextGenerationProvider provider;
  private final AiUsageService usage;
  private final JsonMapper json;
  private final Validator validator;

  public AiTextService(
      TextGenerationProvider provider, AiUsageService usage, JsonMapper json, Validator validator) {
    this.provider = provider;
    this.usage = usage;
    this.json = json;
    this.validator = validator;
  }

  public <T> AiResult<T> generate(AiRequest<T> request) {
    usage.assertWithinBudget(provider);

    RenderedPrompt prompt = request.prompt();
    StructuredCompletion completion =
        provider.generate(
            new StructuredPrompt(
                request.operation(),
                prompt.systemPrompt(),
                prompt.userPrompt(),
                request.schemaName(),
                request.jsonSchema()));

    usage.record(
        request.projectId(),
        request.jobId(),
        provider.name(),
        request.operation(),
        completion,
        prompt);

    T value = parse(completion.json(), request);
    return new AiResult<>(
        value,
        provider.name(),
        completion.model(),
        completion.inputTokens(),
        completion.outputTokens(),
        completion.costUsd(),
        prompt.name(),
        prompt.version());
  }

  private <T> T parse(String body, AiRequest<T> request) {
    T value;
    try {
      value = json.readValue(body, request.type());
    } catch (JacksonException e) {
      throw new AiProviderException(
          "Output for '%s' did not match %s: %s"
              .formatted(request.operation(), request.type().getSimpleName(), e.getOriginalMessage()),
          e);
    }
    Set<ConstraintViolation<T>> violations = validator.validate(value);
    if (!violations.isEmpty()) {
      String details =
          violations.stream()
              .map(v -> v.getPropertyPath() + " " + v.getMessage())
              .sorted()
              .collect(Collectors.joining(", "));
      throw new AiProviderException(
          "Output for '%s' failed validation: %s".formatted(request.operation(), details));
    }
    return value;
  }

  /**
   * @param operation stable use-case name (also selects the fake provider's canned response)
   * @param prompt rendered prompt template
   * @param schemaName JSON schema identifier
   * @param jsonSchema schema the response must satisfy
   * @param type record the JSON is parsed into; may carry Bean Validation constraints
   * @param projectId optional project for cost attribution
   * @param jobId optional job for traceability
   */
  public record AiRequest<T>(
      String operation,
      RenderedPrompt prompt,
      String schemaName,
      Map<String, Object> jsonSchema,
      Class<T> type,
      UUID projectId,
      UUID jobId) {}

  /** Parsed output plus generation metadata worth storing alongside generated content. */
  public record AiResult<T>(
      T value,
      String provider,
      String model,
      long inputTokens,
      long outputTokens,
      java.math.BigDecimal costUsd,
      String promptName,
      int promptVersion) {

    public Map<String, Object> metadata() {
      return Map.of(
          "provider", provider,
          "model", model,
          "inputTokens", inputTokens,
          "outputTokens", outputTokens,
          "costUsd", costUsd,
          "prompt", promptName + "@v" + promptVersion);
    }
  }
}
