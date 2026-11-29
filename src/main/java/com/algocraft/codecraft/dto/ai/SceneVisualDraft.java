package com.algocraft.codecraft.dto.ai;

import com.algocraft.codecraft.model.enums.VisualType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code scene.visual}: a new visual plan for one scene. */
public record SceneVisualDraft(
    @NotBlank @Size(max = 200) String title,
    @NotNull VisualType visualType,
    @NotBlank @Size(max = 4000) String visualPrompt,
    @Size(max = 8000) String codeSnippet,
    @Size(max = 30) String codeLanguage,
    @NotNull @Size(max = 20) List<@NotBlank @Size(max = 200) String> requiredAssets) {

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties", ScenePlan.visualProperties(),
          "required", ScenePlan.VISUAL_REQUIRED,
          "additionalProperties", false);
}
