package com.algocraft.codecraft.service.voice;

/**
 * Vendor-neutral text-to-speech (PLAN.md §5). Budget checks, usage records and file storage happen
 * in the caller, so business code never depends on a specific vendor.
 *
 * <p>Implementations throw {@code AiProviderException} for transient failures (retried) and {@code
 * AiConfigurationException} for permanent ones.
 */
public interface VoiceGenerationProvider {

  /** Short identifier stored with assets and usage records, e.g. {@code elevenlabs}. */
  String name();

  /** Default model used when a voice profile does not name one. */
  String model();

  /** Free providers (the offline fake) are exempt from the monthly budget check. */
  default boolean isFree() {
    return false;
  }

  SpeechResult synthesize(SpeechRequest request);
}
