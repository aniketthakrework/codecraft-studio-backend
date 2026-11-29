package com.algocraft.codecraft.service.render;

import com.algocraft.codecraft.exception.NonRetryableException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs one FFmpeg process: arguments are passed directly (no shell), output goes to a log file in
 * the working folder, and the process is killed on timeout or when the job is cancelled.
 */
@Component
public class FfmpegRunner {

  private static final Logger log = LoggerFactory.getLogger(FfmpegRunner.class);
  private static final int LOG_TAIL_CHARS = 1200;

  /** Thrown when the job was cancelled while FFmpeg was running. */
  public static class Cancelled extends RuntimeException {
    public Cancelled() {
      super("Render cancelled");
    }
  }

  public void run(
      Path ffmpeg,
      List<String> args,
      Path workDir,
      String logName,
      Duration timeout,
      BooleanSupplier cancelled) {
    List<String> command = new ArrayList<>();
    command.add(ffmpeg.toString());
    command.addAll(args);
    Path logFile = workDir.resolve(logName + ".log");
    Process process;
    try {
      process =
          new ProcessBuilder(command)
              .directory(workDir.toFile())
              .redirectErrorStream(true)
              .redirectOutput(logFile.toFile())
              .redirectInput(ProcessBuilder.Redirect.DISCARD.file())
              .start();
    } catch (IOException e) {
      throw new NonRetryableException("Cannot start FFmpeg: " + e.getMessage());
    }
    long deadline = System.nanoTime() + timeout.toNanos();
    try {
      while (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
        if (cancelled.getAsBoolean()) {
          process.destroyForcibly();
          throw new Cancelled();
        }
        if (System.nanoTime() > deadline) {
          process.destroyForcibly();
          throw new NonRetryableException(
              "FFmpeg (%s) did not finish within %s".formatted(logName, timeout));
        }
      }
    } catch (InterruptedException e) {
      process.destroyForcibly();
      Thread.currentThread().interrupt();
      throw new Cancelled();
    }
    if (process.exitValue() != 0) {
      String tail = tail(logFile);
      log.warn("FFmpeg {} failed (exit {}):\n{}", logName, process.exitValue(), tail);
      // FFmpeg failures are deterministic for the same inputs: retrying would fail again.
      throw new NonRetryableException(
          "FFmpeg (%s) failed with exit code %d: %s".formatted(logName, process.exitValue(), lastLine(tail)));
    }
  }

  private static String tail(Path logFile) {
    try {
      String text = Files.readString(logFile, StandardCharsets.UTF_8);
      return text.length() <= LOG_TAIL_CHARS ? text : text.substring(text.length() - LOG_TAIL_CHARS);
    } catch (IOException e) {
      return "(no log)";
    }
  }

  private static String lastLine(String text) {
    String[] lines = text.strip().split("\\R");
    return lines.length == 0 ? "" : lines[lines.length - 1];
  }
}
