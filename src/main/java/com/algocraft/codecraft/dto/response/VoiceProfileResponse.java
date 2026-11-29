package com.algocraft.codecraft.dto.response;

import com.algocraft.codecraft.model.VoiceProfile;
import com.algocraft.codecraft.model.VoiceSettings;
import java.util.UUID;

public record VoiceProfileResponse(
    UUID id,
    String name,
    String voiceId,
    String modelId,
    VoiceSettings settings,
    boolean isDefault,
    long version) {

  public static VoiceProfileResponse from(VoiceProfile p) {
    return new VoiceProfileResponse(
        p.getId(),
        p.getName(),
        p.getVoiceId(),
        p.getModelId(),
        p.getSettings(),
        p.isDefaultProfile(),
        p.getVersion());
  }
}
