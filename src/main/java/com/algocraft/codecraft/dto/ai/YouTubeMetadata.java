package com.algocraft.codecraft.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Structured AI output for {@code publish.metadata}. */
public record YouTubeMetadata(
    @NotNull @Size(min = 1, max = 6) List<@NotBlank @Size(max = 100) String> titles,
    @NotBlank @Size(max = 3000) String description,
    @NotNull @Size(max = 25) List<@NotBlank @Size(max = 60) String> tags,
    @NotNull @Size(max = 5) List<@NotBlank @Pattern(regexp = "#\\S+") @Size(max = 40) String> hashtags) {

  private static final Map<String, Object> STRINGS =
      Map.of("type", "array", "items", Map.of("type", "string"));

  public static final Map<String, Object> SCHEMA =
      Map.of(
          "type", "object",
          "properties",
              Map.of(
                  "titles", STRINGS,
                  "description", Map.of("type", "string"),
                  "tags", STRINGS,
                  "hashtags", STRINGS),
          "required", List.of("titles", "description", "tags", "hashtags"),
          "additionalProperties", false);
}
