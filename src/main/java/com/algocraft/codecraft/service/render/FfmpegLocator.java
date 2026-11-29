package com.algocraft.codecraft.service.render;

import com.algocraft.codecraft.config.RenderProperties;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Finds the ffmpeg executable: the configured path, then PATH, then the per-user install folder
 * ({@code %LOCALAPPDATA%\Programs\ffmpeg\bin}), so a freshly installed FFmpeg works without
 * restarting the IDE.
 */
@Component
public class FfmpegLocator {

  private static final Logger log = LoggerFactory.getLogger(FfmpegLocator.class);
  private static final boolean WINDOWS =
      System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

  private final RenderProperties properties;
  private volatile Optional<Path> cached;

  public FfmpegLocator(RenderProperties properties) {
    this.properties = properties;
  }

  public Optional<Path> ffmpeg() {
    Optional<Path> found = cached;
    if (found == null || found.isEmpty()) {
      boolean firstLookup = found == null;
      found = find(); // looked up again while missing, so installing FFmpeg needs no restart
      cached = found;
      if (found.isPresent()) {
        log.info("FFmpeg: {}", found.get());
      } else if (firstLookup) {
        log.warn("FFmpeg not found; rendering is unavailable until it is installed");
      }
    }
    return found;
  }

  private Optional<Path> find() {
    String exe = WINDOWS ? "ffmpeg.exe" : "ffmpeg";
    List<Path> candidates = new ArrayList<>();
    String configured = properties.ffmpegPath();
    if (configured != null && !configured.isBlank()) {
      Path p = Path.of(configured.strip());
      candidates.add(Files.isDirectory(p) ? p.resolve(exe) : p);
    }
    String path = System.getenv("PATH");
    if (path != null) {
      for (String dir : path.split(File.pathSeparator)) {
        if (!dir.isBlank()) {
          candidates.add(Path.of(dir.strip()).resolve(exe));
        }
      }
    }
    String localAppData = System.getenv("LOCALAPPDATA");
    if (localAppData != null) {
      candidates.add(Path.of(localAppData, "Programs", "ffmpeg", "bin", exe));
    }
    return candidates.stream().filter(Files::isRegularFile).findFirst();
  }
}
