package com.algocraft.codecraft.dto.ai;

import com.algocraft.codecraft.model.enums.AudienceLevel;
import com.algocraft.codecraft.model.enums.TopicCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code topic.generate}. Constraints reject unusable model output. */
public record TopicIdeas(@NotEmpty @Size(max = 20) List<@Valid Idea> topics) {

  public record Idea(
      @NotBlank @Size(max = 120) String title,
      @NotBlank @Size(max = 400) String hook,
      @NotBlank @Size(max = 1000) String rationale,
      @NotNull @Size(min = 2, max = 8) List<@NotBlank @Size(max = 300) String> keyPoints,
      @NotNull TopicCategory category,
      @NotNull AudienceLevel difficulty) {}

  /** Strict JSON schema sent to the provider; mirrors the records above. */
  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "topics",
                  Map.of(
                      "type", "array",
                      "items",
                          Map.of(
                              "type", "object",
                              "properties",
                                  Map.of(
                                      "title", Map.of("type", "string"),
                                      "hook", Map.of("type", "string"),
                                      "rationale", Map.of("type", "string"),
                                      "keyPoints",
                                          Map.of("type", "array", "items", Map.of("type", "string")),
                                      "category",
                                          Map.of("type", "string", "enum", names(TopicCategory.values())),
                                      "difficulty",
                                          Map.of("type", "string", "enum", names(AudienceLevel.values()))),
                              "required",
                                  List.of(
                                      "title", "hook", "rationale", "keyPoints", "category", "difficulty"),
                              "additionalProperties", false))),
          "required", List.of("topics"),
          "additionalProperties", false);

  private static List<String> names(Enum<?>[] values) {
    return java.util.Arrays.stream(values).map(Enum::name).toList();
  }
}
