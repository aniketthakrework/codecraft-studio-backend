package com.algocraft.codecraft.dto.ai;

import com.algocraft.codecraft.model.enums.SourceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code research.plan}: pages worth reading. */
public record ResearchPlan(@NotNull @Size(max = 12) List<@Valid Candidate> sources) {

  public record Candidate(
      @NotBlank @Size(max = 2000) String url,
      @NotBlank @Size(max = 500) String title,
      @NotNull SourceType sourceType,
      @NotBlank @Size(max = 1000) String reason) {}

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "sources",
                  Map.of(
                      "type", "array",
                      "items",
                          Map.of(
                              "type", "object",
                              "properties",
                                  Map.of(
                                      "url", Map.of("type", "string"),
                                      "title", Map.of("type", "string"),
                                      "sourceType",
                                          Map.of(
                                              "type", "string",
                                              "enum",
                                                  Arrays.stream(SourceType.values())
                                                      .map(Enum::name)
                                                      .toList()),
                                      "reason", Map.of("type", "string")),
                              "required", List.of("url", "title", "sourceType", "reason"),
                              "additionalProperties", false))),
          "required", List.of("sources"),
          "additionalProperties", false);
}
