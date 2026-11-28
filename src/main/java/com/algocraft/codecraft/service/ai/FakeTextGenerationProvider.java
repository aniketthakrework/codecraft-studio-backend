package com.algocraft.codecraft.service.ai;

import com.algocraft.codecraft.exception.AiConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;

/**
 * Offline provider for development and tests. Returns {@code classpath:fake-ai/<operation>.json}
 * for each operation, so new AI features only need a canned response file to be exercised end to
 * end without a key or any cost.
 */
public class FakeTextGenerationProvider implements TextGenerationProvider {

  static final String RESOURCE_DIR = "fake-ai/";

  @Override
  public String name() {
    return "fake";
  }

  @Override
  public String model() {
    return "fake";
  }

  @Override
  public boolean isFree() {
    return true;
  }

  @Override
  public StructuredCompletion generate(StructuredPrompt prompt) {
    var resource = new ClassPathResource(RESOURCE_DIR + prompt.operation() + ".json");
    if (!resource.exists()) {
      throw new AiConfigurationException(
          "Fake AI provider has no canned response for operation '%s' (expected %s)"
              .formatted(prompt.operation(), resource.getPath()));
    }
    try (InputStream in = resource.getInputStream()) {
      String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      return new StructuredCompletion(
          json,
          model(),
          estimateTokens(prompt.systemPrompt()) + estimateTokens(prompt.userPrompt()),
          estimateTokens(json),
          BigDecimal.ZERO);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Rough heuristic (~4 characters per token) so usage screens show plausible numbers. */
  private static long estimateTokens(String text) {
    return text == null ? 0 : Math.ceilDiv(text.length(), 4);
  }
}
