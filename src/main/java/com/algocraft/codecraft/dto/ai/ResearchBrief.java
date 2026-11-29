package com.algocraft.codecraft.dto.ai;

import com.algocraft.codecraft.model.enums.FactConfidence;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code research.brief}, written only from fetched excerpts. */
public record ResearchBrief(
    @NotBlank @Size(max = 3000) String summary,
    @NotEmpty @Size(max = 30) List<@Valid Fact> facts,
    @NotNull @Size(max = 20) List<@NotBlank @Size(max = 200) String> outline) {

  /**
   * @param sourceRef id of the excerpt that states the claim (e.g. "S2"); null for the AI's own
   *     explanation
   */
  public record Fact(
      @NotBlank @Size(max = 1000) String claim,
      @NotBlank @Size(max = 2000) String explanation,
      @Size(max = 10) String sourceRef,
      @NotNull FactConfidence confidence) {}

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "summary", Map.of("type", "string"),
                  "facts",
                      Map.of(
                          "type", "array",
                          "items",
                              Map.of(
                                  "type", "object",
                                  "properties",
                                      Map.of(
                                          "claim", Map.of("type", "string"),
                                          "explanation", Map.of("type", "string"),
                                          "sourceRef", Map.of("type", List.of("string", "null")),
                                          "confidence",
                                              Map.of(
                                                  "type", "string",
                                                  "enum",
                                                      Arrays.stream(FactConfidence.values())
                                                          .map(Enum::name)
                                                          .toList())),
                                  "required",
                                      List.of("claim", "explanation", "sourceRef", "confidence"),
                                  "additionalProperties", false)),
                  "outline", Map.of("type", "array", "items", Map.of("type", "string"))),
          "required", List.of("summary", "facts", "outline"),
          "additionalProperties", false);
}
