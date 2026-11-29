package com.algocraft.codecraft.dto.ai;

import com.algocraft.codecraft.model.enums.ScriptSectionKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code script.generate}: a whole script built from verified facts. */
public record ScriptDraft(
    @NotBlank @Size(max = 300) String title,
    @NotEmpty @Size(max = 30) List<@Valid @NotNull Section> sections) {

  /**
   * @param factRefs ids of the verified facts the narration relies on (e.g. "F3")
   */
  public record Section(
      @NotNull ScriptSectionKind kind,
      @NotBlank @Size(max = 200) String heading,
      @NotBlank @Size(max = 12000) String narration,
      @NotNull @Size(max = 30) List<@NotBlank @Size(max = 10) String> factRefs) {}

  static final Map<String, Object> FACT_REFS =
      Map.of("type", "array", "items", Map.of("type", "string"));

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "title", Map.of("type", "string"),
                  "sections",
                      Map.of(
                          "type", "array",
                          "items",
                              Map.of(
                                  "type", "object",
                                  "properties",
                                      Map.of(
                                          "kind",
                                              Map.of(
                                                  "type", "string",
                                                  "enum",
                                                      Arrays.stream(ScriptSectionKind.values())
                                                          .map(Enum::name)
                                                          .toList()),
                                          "heading", Map.of("type", "string"),
                                          "narration", Map.of("type", "string"),
                                          "factRefs", FACT_REFS),
                                  "required", List.of("kind", "heading", "narration", "factRefs"),
                                  "additionalProperties", false))),
          "required", List.of("title", "sections"),
          "additionalProperties", false);
}
