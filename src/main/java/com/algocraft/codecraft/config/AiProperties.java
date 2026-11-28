package com.algocraft.codecraft.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** AI provider settings ({@code codecraft.ai.*}). API keys come from environment variables only. */
@Validated
@ConfigurationProperties(prefix = "codecraft.ai")
public record AiProperties(
    @NotNull TextProvider textProvider, @Valid @NotNull Budget budget, @Valid @NotNull OpenAi openai) {

  public enum TextProvider {
    /** Canned responses from {@code classpath:fake-ai/}; free, offline, deterministic. */
    FAKE,
    OPENAI
  }

  /**
   * Monthly spend guard. Provider costs are tracked in USD and converted for the limit check.
   *
   * @param monthlyLimitInr new AI calls are refused once this month's spend reaches the limit
   * @param usdToInrRate conversion rate used for the limit check
   */
  public record Budget(@PositiveOrZero BigDecimal monthlyLimitInr, @Positive BigDecimal usdToInrRate) {}

  /**
   * OpenAI settings. {@code apiKey}, {@code model} and both prices are required when {@code
   * text-provider} is {@code openai}; prices come from the OpenAI pricing page for the chosen model.
   */
  public record OpenAi(
      String apiKey,
      @NotNull String baseUrl,
      String model,
      BigDecimal inputPricePerMillionUsd,
      BigDecimal outputPricePerMillionUsd,
      @Positive int maxOutputTokens,
      @NotNull Duration timeout) {}
}
