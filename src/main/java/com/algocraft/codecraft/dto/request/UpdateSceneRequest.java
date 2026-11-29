package com.algocraft.codecraft.dto.request;

import com.algocraft.codecraft.model.enums.VisualType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Hand edits to one scene; {@code version} is the scene's optimistic-locking version. */
public record UpdateSceneRequest(
    @NotNull Long version,
    @NotBlank @Size(max = 200) String title,
    @NotBlank @Size(max = 4000) String narration,
    @NotNull VisualType visualType,
    @NotBlank @Size(max = 4000) String visualPrompt,
    @Size(max = 8000) String codeSnippet,
    @Size(max = 30) String codeLanguage,
    @Size(max = 20) List<@NotBlank @Size(max = 200) String> requiredAssets) {}
