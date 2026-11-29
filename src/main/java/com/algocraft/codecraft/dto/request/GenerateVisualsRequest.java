package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Generate scene visuals.
 *
 * @param sceneIds null = every scene of the project
 * @param force regenerate even scenes whose visuals are up to date
 */
public record GenerateVisualsRequest(@Size(max = 200) List<@NotNull UUID> sceneIds, boolean force) {}
