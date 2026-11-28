package com.algocraft.codecraft.service.ai;

import com.algocraft.codecraft.config.AiProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.exception.NonRetryableException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * OpenAI Chat Completions with Structured Outputs ({@code response_format: json_schema, strict}).
 * The API key is sent only from the backend and never logged.
 */
public class OpenAiTextGenerationProvider implements TextGenerationProvider {

  private static final Logger log = LoggerFactory.getLogger(OpenAiTextGenerationProvider.class);
  private static final BigDecimal ONE_MILLION = BigDecimal.valueOf(1_000_000);

  private final AiProperties.OpenAi config;
  private final RestClient client;
  private final JsonMapper json;

  public OpenAiTextGenerationProvider(
      AiProperties.OpenAi config, RestClient.Builder builder, JsonMapper json) {
    validate(config);
    this.config = config;
    this.json = json;
    this.client =
        builder
            .baseUrl(config.baseUrl())
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + config.apiKey())
            .build();
  }

  @Override
  public String name() {
    return "openai";
  }

  @Override
  public String model() {
    return config.model();
  }

  @Override
  public StructuredCompletion generate(StructuredPrompt prompt) {
    String body =
        json.writeValueAsString(
            Map.of(
                "model", config.model(),
                "messages",
                    List.of(
                        Map.of("role", "system", "content", prompt.systemPrompt()),
                        Map.of("role", "user", "content", prompt.userPrompt())),
                "response_format",
                    Map.of(
                        "type", "json_schema",
                        "json_schema",
                            Map.of(
                                "name", prompt.schemaName(),
                                "strict", true,
                                "schema", prompt.jsonSchema())),
                "max_completion_tokens", config.maxOutputTokens()));

    HttpResult response = post(body);
    if (response.status() >= 400) {
      throw classifyError(response);
    }
    return parse(response.body(), prompt.operation());
  }

  private HttpResult post(String body) {
    try {
      return client
          .post()
          .uri("/chat/completions")
          .contentType(MediaType.APPLICATION_JSON)
          .body(body)
          .exchange(
              (request, res) ->
                  new HttpResult(
                      res.getStatusCode().value(),
                      new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    } catch (ResourceAccessException e) {
      throw new AiProviderException("OpenAI request failed: " + e.getMessage(), e);
    }
  }

  private StructuredCompletion parse(String body, String operation) {
    JsonNode root;
    try {
      root = json.readTree(body);
    } catch (JacksonException e) {
      throw new AiProviderException("OpenAI returned a non-JSON response", e);
    }
    JsonNode choice = root.path("choices").path(0);
    JsonNode message = choice.path("message");
    String finishReason = choice.path("finish_reason").asString("");

    if (!message.path("refusal").isNull() && !message.path("refusal").isMissingNode()) {
      throw new NonRetryableException(
          "Model refused '%s': %s".formatted(operation, message.path("refusal").asString()));
    }
    if ("length".equals(finishReason)) {
      throw new AiConfigurationException(
          "Output for '%s' was cut off at max-output-tokens (%d); raise codecraft.ai.openai.max-output-tokens"
              .formatted(operation, config.maxOutputTokens()));
    }
    String content = message.path("content").asString(null);
    if (content == null || content.isBlank()) {
      throw new AiProviderException(
          "OpenAI returned no content (finish_reason=%s)".formatted(finishReason));
    }

    long in = root.path("usage").path("prompt_tokens").asLong(0);
    long out = root.path("usage").path("completion_tokens").asLong(0);
    String servedBy = root.path("model").asString(config.model());
    return new StructuredCompletion(content, servedBy, in, out, cost(in, out));
  }

  private RuntimeException classifyError(HttpResult response) {
    String code = "";
    String message = response.body();
    try {
      JsonNode error = json.readTree(response.body()).path("error");
      code = error.path("code").asString("");
      message = error.path("message").asString(message);
    } catch (JacksonException ignored) {
      // keep raw body
    }
    String detail = "OpenAI HTTP %d: %s".formatted(response.status(), message);
    log.warn("{} (code={})", detail, code);
    int status = response.status();
    if (status == 401 || status == 403) {
      return new AiConfigurationException("OpenAI rejected the API key. " + detail);
    }
    if (status == 429 && "insufficient_quota".equals(code)) {
      return new AiConfigurationException("OpenAI account has no remaining quota. " + detail);
    }
    if (status == 429 || status == 408 || status == 409 || status >= 500) {
      return new AiProviderException(detail);
    }
    return new AiConfigurationException(detail);
  }

  BigDecimal cost(long inputTokens, long outputTokens) {
    return config
        .inputPricePerMillionUsd()
        .multiply(BigDecimal.valueOf(inputTokens))
        .add(config.outputPricePerMillionUsd().multiply(BigDecimal.valueOf(outputTokens)))
        .divide(ONE_MILLION, 6, RoundingMode.HALF_UP);
  }

  private static void validate(AiProperties.OpenAi c) {
    StringBuilder missing = new StringBuilder();
    if (c.apiKey() == null || c.apiKey().isBlank()) missing.append(" OPENAI_API_KEY");
    if (c.model() == null || c.model().isBlank()) missing.append(" OPENAI_MODEL");
    if (c.inputPricePerMillionUsd() == null) missing.append(" OPENAI_INPUT_PRICE_PER_MILLION");
    if (c.outputPricePerMillionUsd() == null) missing.append(" OPENAI_OUTPUT_PRICE_PER_MILLION");
    if (!missing.isEmpty()) {
      throw new AiConfigurationException(
          "AI_TEXT_PROVIDER=openai but these settings are missing:" + missing);
    }
  }

  private record HttpResult(int status, String body) {}
}
