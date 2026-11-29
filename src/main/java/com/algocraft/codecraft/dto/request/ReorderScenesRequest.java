package com.algocraft.codecraft.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Every scene of the project, in the new order. */
public record ReorderScenesRequest(@NotEmpty List<@NotNull UUID> sceneIds) {}
