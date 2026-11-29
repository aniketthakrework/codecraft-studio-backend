package com.algocraft.codecraft.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Illustration generation ({@code codecraft.images.*}). OpenAI images reuse {@code
 * OPENAI_API_KEY} from the text settings.
 */
@Validated
@ConfigurationProperties(prefix = "codecraft.images")
public record ImageProperties(@NotNull Provider provider, @Valid @NotNull OpenAi openai) {

  public enum Provider {
    /** Abstract placeholder art drawn locally; free and offline. */
    FAKE,
    OPENAI
  }

  /**
   * @param size requested size, e.g. {@code 1536x1024} (cropped to 16:9 afterwards)
   * @param pricePerImageUsd required with {@code openai}; from the OpenAI pricing page
   */
  public record OpenAi(
      @NotBlank String model,
      @NotBlank String size,
      @NotBlank String quality,
      BigDecimal pricePerImageUsd,
      @NotNull Duration timeout) {}
}
