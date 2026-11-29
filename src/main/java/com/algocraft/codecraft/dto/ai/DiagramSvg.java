package com.algocraft.codecraft.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code visual.diagram}: one SVG diagram. */
public record DiagramSvg(
    @NotBlank @Size(max = 150_000) String svg, @NotBlank @Size(max = 500) String caption) {

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of("svg", Map.of("type", "string"), "caption", Map.of("type", "string")),
          "required", List.of("svg", "caption"),
          "additionalProperties", false);
}
