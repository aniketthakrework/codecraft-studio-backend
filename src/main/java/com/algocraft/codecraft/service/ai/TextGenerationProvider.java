package com.algocraft.codecraft.service.ai;

/**
 * Vendor-neutral structured text generation. Implementations return JSON that conforms to the
 * schema in the prompt; parsing, validation, budget checks and usage tracking happen in {@link
 * AiTextService}, so business code never depends on a specific vendor.
 *
 * <p>Implementations throw {@code AiProviderException} for transient failures (retried) and {@code
 * AiConfigurationException} for permanent ones.
 */
public interface TextGenerationProvider {

  /** Short identifier stored with usage records, e.g. {@code openai}. */
  String name();

  /** The model that will serve requests (shown in usage summaries). */
  String model();

  /** Free providers (the offline fake) are exempt from the monthly budget check. */
  default boolean isFree() {
    return false;
  }

  StructuredCompletion generate(StructuredPrompt prompt);
}
