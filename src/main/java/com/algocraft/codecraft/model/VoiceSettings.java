package com.algocraft.codecraft.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

/**
 * Delivery settings of a voice profile (ElevenLabs semantics; other providers may ignore some).
 *
 * @param stability 0–1; lower is more expressive, higher more consistent
 * @param similarityBoost 0–1; how closely to match the original voice
 * @param style 0–1; style exaggeration
 * @param speed 0.7–1.2; speaking rate
 * @param speakerBoost boosts similarity to the speaker
 */
public record VoiceSettings(
    @DecimalMin("0") @DecimalMax("1") double stability,
    @DecimalMin("0") @DecimalMax("1") double similarityBoost,
    @DecimalMin("0") @DecimalMax("1") double style,
    @DecimalMin("0.7") @DecimalMax("1.2") double speed,
    boolean speakerBoost) {

  public static final VoiceSettings DEFAULT = new VoiceSettings(0.5, 0.75, 0.0, 1.0, true);

  /** Stable text form, part of the narration fingerprint. */
  public String fingerprint() {
    return String.format(
        java.util.Locale.ROOT,
        "s=%.2f;sb=%.2f;st=%.2f;sp=%.2f;b=%s",
        stability,
        similarityBoost,
        style,
        speed,
        speakerBoost);
  }
}
