package com.algocraft.codecraft.dto.ai;

import com.algocraft.codecraft.model.enums.VisualType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code scene.plan}: the approved script split into scenes. */
public record ScenePlan(@NotEmpty @Size(max = 60) List<@Valid @NotNull Scene> scenes) {

  /**
   * @param sectionIndex 1-based script section the narration is taken from
   * @param narration copied verbatim from the script
   */
  public record Scene(
      @NotNull @Min(1) Integer sectionIndex,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 4000) String narration,
      @NotNull VisualType visualType,
      @NotBlank @Size(max = 4000) String visualPrompt,
      @Size(max = 8000) String codeSnippet,
      @Size(max = 30) String codeLanguage,
      @NotNull @Size(max = 20) List<@NotBlank @Size(max = 200) String> requiredAssets) {}

  /** Visual fields shared with {@link SceneVisualDraft}. */
  static Map<String, Object> visualProperties() {
    Map<String, Object> p = new HashMap<>();
    p.put("title", Map.of("type", "string"));
    p.put(
        "visualType",
        Map.of(
            "type", "string",
            "enum", Arrays.stream(VisualType.values()).map(Enum::name).toList()));
    p.put("visualPrompt", Map.of("type", "string"));
    p.put("codeSnippet", Map.of("type", List.of("string", "null")));
    p.put("codeLanguage", Map.of("type", List.of("string", "null")));
    p.put("requiredAssets", Map.of("type", "array", "items", Map.of("type", "string")));
    return p;
  }

  static final List<String> VISUAL_REQUIRED =
      List.of("title", "visualType", "visualPrompt", "codeSnippet", "codeLanguage", "requiredAssets");

  public static final Map<String, Object> SCHEMA;

  static {
    Map<String, Object> props = visualProperties();
    props.put("sectionIndex", Map.of("type", "integer"));
    props.put("narration", Map.of("type", "string"));
    List<String> required = new java.util.ArrayList<>(VISUAL_REQUIRED);
    required.add("sectionIndex");
    required.add("narration");
    SCHEMA =
        Map.of(
            "type", "object",
            "properties",
                Map.of(
                    "scenes",
                    Map.of(
                        "type", "array",
                        "items",
                            Map.of(
                                "type", "object",
                                "properties", props,
                                "required", required,
                                "additionalProperties", false))),
            "required", List.of("scenes"),
            "additionalProperties", false);
  }
}
