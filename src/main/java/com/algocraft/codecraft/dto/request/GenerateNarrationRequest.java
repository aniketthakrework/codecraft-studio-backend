package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Generate scene narration.
 *
 * @param voiceProfileId null = the default profile
 * @param sceneIds null = every scene of the project
 * @param force regenerate even scenes whose audio is up to date
 */
public record GenerateNarrationRequest(
    UUID voiceProfileId, @Size(max = 200) List<@NotNull UUID> sceneIds, boolean force) {}
