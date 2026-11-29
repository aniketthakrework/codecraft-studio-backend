package com.algocraft.codecraft.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Script settings ({@code codecraft.script.*}).
 *
 * @param wordsPerMinute narration speed used for word targets and duration estimates
 */
@Validated
@ConfigurationProperties(prefix = "codecraft.script")
public record ScriptProperties(@Min(80) @Max(220) int wordsPerMinute) {

  public int targetWords(int durationSeconds) {
    return Math.round(durationSeconds * wordsPerMinute / 60f);
  }

  public int estimateSeconds(int words) {
    return Math.round(words * 60f / wordsPerMinute);
  }
}
