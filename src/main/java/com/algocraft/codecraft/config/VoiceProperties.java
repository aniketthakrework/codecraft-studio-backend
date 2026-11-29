package com.algocraft.codecraft.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Text-to-speech settings ({@code codecraft.voice.*}). API keys come from environment variables. */
@Validated
@ConfigurationProperties(prefix = "codecraft.voice")
public record VoiceProperties(@NotNull Provider provider, @Valid @NotNull ElevenLabs elevenlabs) {

  public enum Provider {
    /** Placeholder WAV tones paced like speech; free and offline. */
    FAKE,
    ELEVENLABS
  }

  /**
   * ElevenLabs settings. {@code apiKey} and {@code pricePerThousandCharactersUsd} are required when
   * the provider is {@code elevenlabs}; a voice id comes from the voice profile or {@code
   * defaultVoiceId}.
   *
   * @param outputFormat e.g. {@code mp3_44100_128}
   */
  public record ElevenLabs(
      String apiKey,
      @NotBlank String baseUrl,
      String defaultVoiceId,
      @NotBlank String model,
      @NotBlank String outputFormat,
      BigDecimal pricePerThousandCharactersUsd,
      @NotNull Duration timeout) {}
}
