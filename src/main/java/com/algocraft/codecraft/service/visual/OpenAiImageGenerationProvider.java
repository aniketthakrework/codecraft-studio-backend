package com.algocraft.codecraft.service.visual;

import com.algocraft.codecraft.config.AiProperties;
import com.algocraft.codecraft.config.ImageProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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

/** OpenAI Images API ({@code /images/generations}); the key is shared with text generation. */
public class OpenAiImageGenerationProvider implements ImageGenerationProvider {

  private static final Logger log = LoggerFactory.getLogger(OpenAiImageGenerationProvider.class);

  private final ImageProperties.OpenAi config;
  private final RestClient client;
  private final JsonMapper json;

  public OpenAiImageGenerationProvider(
      ImageProperties.OpenAi config,
      AiProperties.OpenAi openai,
      RestClient.Builder builder,
      JsonMapper json) {
    StringBuilder missing = new StringBuilder();
    if (openai.apiKey() == null || openai.apiKey().isBlank()) missing.append(" OPENAI_API_KEY");
    if (config.pricePerImageUsd() == null) missing.append(" OPENAI_IMAGE_PRICE_USD");
    if (!missing.isEmpty()) {
      throw new AiConfigurationException(
          "IMAGE_PROVIDER=openai but these settings are missing:" + missing);
    }
    this.config = config;
    this.json = json;
    this.client =
        builder
            .baseUrl(openai.baseUrl())
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + openai.apiKey())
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
  public GeneratedImage generate(String prompt) {
    String body =
        json.writeValueAsString(
            Map.of(
                "model", config.model(),
                "prompt", prompt,
                "size", config.size(),
                "quality", config.quality(),
                "n", 1));
    HttpResult result;
    try {
      result =
          client
              .post()
              .uri("/images/generations")
              .contentType(MediaType.APPLICATION_JSON)
              .body(body)
              .exchange(
                  (req, res) ->
                      new HttpResult(
                          res.getStatusCode().value(),
                          new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    } catch (ResourceAccessException e) {
      throw new AiProviderException("OpenAI image request failed: " + e.getMessage(), e);
    }
    int status = result.status();
    String response = result.body();
    JsonNode root;
    try {
      root = json.readTree(response);
    } catch (JacksonException e) {
      throw new AiProviderException("OpenAI returned a non-JSON image response", e);
    }
    if (status >= 400) {
      String message = root.path("error").path("message").asString(response);
      String code = root.path("error").path("code").asString("");
      String detail = "OpenAI images HTTP %d: %s".formatted(status, message);
      log.warn("{} (code={})", detail, code);
      if (status == 429 && !"insufficient_quota".equals(code) || status >= 500 || status == 408) {
        throw new AiProviderException(detail);
      }
      throw new AiConfigurationException(detail);
    }
    String b64 = root.path("data").path(0).path("b64_json").asString("");
    if (b64.isEmpty()) {
      throw new AiProviderException("OpenAI returned no image data");
    }
    return new GeneratedImage(Base64.getDecoder().decode(b64), config.model(), config.pricePerImageUsd());
  }

  private record HttpResult(int status, String body) {}
}
