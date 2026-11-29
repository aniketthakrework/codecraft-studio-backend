package com.algocraft.codecraft.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A narrator voice: provider voice id, optional model and delivery settings. The provider itself
 * is chosen globally ({@code VOICE_PROVIDER}); exactly one profile is the default.
 */
@Entity
@Table(name = "voice_profiles")
public class VoiceProfile extends BaseEntity {

  @Column(nullable = false, length = 100)
  private String name;

  /** Provider voice id; null falls back to the configured default voice. */
  @Column(name = "voice_id", length = 100)
  private String voiceId;

  /** Provider model; null uses the provider default. */
  @Column(name = "model_id", length = 100)
  private String modelId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private VoiceSettings settings = VoiceSettings.DEFAULT;

  @Column(name = "is_default", nullable = false)
  private boolean defaultProfile;

  protected VoiceProfile() {}

  public VoiceProfile(String name, String voiceId, String modelId, VoiceSettings settings) {
    update(name, voiceId, modelId, settings);
  }

  public void update(String name, String voiceId, String modelId, VoiceSettings settings) {
    this.name = name.strip();
    this.voiceId = blankToNull(voiceId);
    this.modelId = blankToNull(modelId);
    this.settings = settings == null ? VoiceSettings.DEFAULT : settings;
  }

  public void markDefault(boolean value) {
    this.defaultProfile = value;
  }

  /** Changes to any of these make existing narration out of date. */
  public String fingerprint() {
    return (voiceId == null ? "-" : voiceId)
        + "|"
        + (modelId == null ? "-" : modelId)
        + "|"
        + settings.fingerprint();
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  public String getName() {
    return name;
  }

  public String getVoiceId() {
    return voiceId;
  }

  public String getModelId() {
    return modelId;
  }

  public VoiceSettings getSettings() {
    return settings;
  }

  public boolean isDefaultProfile() {
    return defaultProfile;
  }
}
