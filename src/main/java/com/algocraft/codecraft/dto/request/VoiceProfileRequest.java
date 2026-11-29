package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.VoiceSettings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Create or update a voice profile.
 *
 * @param voiceId provider voice id (e.g. from the ElevenLabs voice library); blank = configured
 *     default
 * @param makeDefault make this the profile used when none is chosen
 * @param version required on update (optimistic locking)
 */
public record VoiceProfileRequest(
    @NotBlank @Size(max = 100) String name,
    @Size(max = 100) String voiceId,
    @Size(max = 100) String modelId,
    @Valid @NotNull VoiceSettings settings,
    boolean makeDefault,
    Long version) {}
