package com.algocraft.codecraft.dto.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code visual.animation}: keyframes of a programmatic animation. */
public record AnimationFrames(@NotNull @Size(min = 2, max = 4) List<@Valid @NotNull Keyframe> frames) {

  /**
   * @param atFraction when the frame appears, as a fraction of the scene (first frame 0)
   */
  public record Keyframe(
      @NotBlank @Size(max = 150_000) String svg,
      @NotNull @DecimalMin("0") @DecimalMax("1") Double atFraction,
      @NotBlank @Size(max = 500) String caption) {}

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "frames",
                  Map.of(
                      "type", "array",
                      "items",
                          Map.of(
                              "type", "object",
                              "properties",
                                  Map.of(
                                      "svg", Map.of("type", "string"),
                                      "atFraction", Map.of("type", "number"),
                                      "caption", Map.of("type", "string")),
                              "required", List.of("svg", "atFraction", "caption"),
                              "additionalProperties", false))),
          "required", List.of("frames"),
          "additionalProperties", false);
}
