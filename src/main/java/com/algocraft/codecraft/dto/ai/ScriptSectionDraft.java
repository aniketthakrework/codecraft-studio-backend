package com.algocraft.codecraft.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code script.section}: one rewritten section (its kind is kept). */
public record ScriptSectionDraft(
    @NotBlank @Size(max = 200) String heading,
    @NotBlank @Size(max = 12000) String narration,
    @NotNull @Size(max = 30) List<@NotBlank @Size(max = 10) String> factRefs) {

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "heading", Map.of("type", "string"),
                  "narration", Map.of("type", "string"),
                  "factRefs", ScriptDraft.FACT_REFS),
          "required", List.of("heading", "narration", "factRefs"),
          "additionalProperties", false);
}
