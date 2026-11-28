package com.algocraft.codecraft.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "codecraft")
public record CodecraftProperties(
    @NotNull Path workspacePath, @Valid Cors cors, @Valid @NotNull VideoDefaults videoDefaults) {

  public CodecraftProperties {
    if (cors == null) {
      cors = new Cors(List.of("http://localhost:4200"));
    }
  }

  public record Cors(List<String> allowedOrigins) {}

  public record VideoDefaults(
      @NotNull String language,
      @Positive int resolutionWidth,
      @Positive int resolutionHeight,
      @Positive int frameRate,
      @Positive int targetDurationSeconds) {}
}
