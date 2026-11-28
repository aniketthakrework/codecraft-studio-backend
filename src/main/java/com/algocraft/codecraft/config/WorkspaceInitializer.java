package com.algocraft.codecraft.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Ensures the local media workspace layout exists. Generated media lives here, outside the source
 * tree.
 */
@Component
public class WorkspaceInitializer implements ApplicationRunner {

  static final List<String> LAYOUT =
      List.of("projects", "exports/final-videos", "exports/thumbnails");
  private static final Logger log = LoggerFactory.getLogger(WorkspaceInitializer.class);
  private final Path root;

  public WorkspaceInitializer(CodecraftProperties properties) {
    this.root = properties.workspacePath().toAbsolutePath().normalize();
  }

  @Override
  public void run(ApplicationArguments args) {
    try {
      for (String dir : LAYOUT) {
        Files.createDirectories(root.resolve(dir));
      }
      log.info("Media workspace ready at {}", root);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot initialise workspace at " + root, e);
    }
  }
}
