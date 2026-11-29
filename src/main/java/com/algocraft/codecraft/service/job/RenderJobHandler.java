package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.config.RenderProperties;
import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.RenderService;
import com.algocraft.codecraft.service.RenderService.RenderInput;
import com.algocraft.codecraft.service.RenderService.SceneInput;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import com.algocraft.codecraft.service.render.FfmpegRunner;
import com.algocraft.codecraft.service.render.RenderCommands;
import com.algocraft.codecraft.service.render.SubtitleBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Renders the final video: one segment per scene (frames over narration, cross-faded for
 * animations), then a lossless join with the subtitle track. Runs in a scratch folder inside the
 * project's workspace, removed afterwards whatever happens.
 */
@Component
public class RenderJobHandler implements JobHandler {

  private final RenderService render;
  private final FfmpegRunner runner;
  private final WorkspaceStorage storage;
  private final RenderProperties properties;

  public RenderJobHandler(
      RenderService render, FfmpegRunner runner, WorkspaceStorage storage, RenderProperties properties) {
    this.render = render;
    this.runner = runner;
    this.storage = storage;
    this.properties = properties;
  }

  @Override
  public JobType type() {
    return JobType.VIDEO_RENDER;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    UUID projectId = context.projectId();
    if (projectId == null) {
      throw new NonRetryableException("Render job has no project");
    }
    context.progress(2, "Checking inputs");
    RenderInput input = render.beginRender(projectId);
    Path work = storage.scratchDir(projectId, "tmp-" + context.jobId());
    try {
      List<SubtitleBuilder.SceneWords> words = new ArrayList<>();
      StringBuilder list = new StringBuilder();
      long offsetMs = 0;
      int n = input.scenes().size();
      for (int i = 0; i < n; i++) {
        SceneInput scene = input.scenes().get(i);
        context.progress(
            5 + 85 * i / n, "Rendering scene %d (%d of %d)".formatted(scene.sequenceNumber(), i + 1, n));
        long sceneMs = scene.audioMs() + properties.sceneGapMs();
        double seconds = sceneMs / 1000.0;
        List<RenderCommands.FrameInput> frames = new ArrayList<>();
        for (int k = 0; k < scene.frames().size(); k++) {
          var f = scene.frames().get(k);
          frames.add(new RenderCommands.FrameInput(f.file().toString(), k == 0 ? 0 : f.atFraction() * seconds));
        }
        String segment = "seg-%03d.mp4".formatted(i);
        runner.run(
            input.ffmpeg(),
            RenderCommands.segment(properties, frames, scene.audio().toString(), seconds, segment),
            work,
            "scene-" + scene.sequenceNumber(),
            properties.processTimeout(),
            context::isCancelRequested);
        list.append("file '").append(segment).append("'\n");
        words.add(new SubtitleBuilder.SceneWords(offsetMs, scene.words()));
        offsetMs += sceneMs;
      }

      context.progress(90, "Joining scenes and adding subtitles");
      String srt = SubtitleBuilder.srt(words);
      Files.writeString(work.resolve("segments.txt"), list, StandardCharsets.UTF_8);
      Files.writeString(work.resolve("subtitles.srt"), srt, StandardCharsets.UTF_8);
      String subtitles = properties.subtitleTrack() && !srt.isBlank() ? "subtitles.srt" : null;
      if (input.music() == null) {
        runner.run(
            input.ffmpeg(),
            RenderCommands.concat(properties, "segments.txt", subtitles, "video.mp4"),
            work,
            "concat",
            properties.processTimeout(),
            context::isCancelRequested);
      } else {
        runner.run(
            input.ffmpeg(),
            RenderCommands.concat(properties, "segments.txt", null, "joined.mp4"),
            work,
            "concat",
            properties.processTimeout(),
            context::isCancelRequested);
        context.progress(94, "Mixing background music");
        runner.run(
            input.ffmpeg(),
            RenderCommands.mixMusic(
                properties,
                "joined.mp4",
                input.music().file().toString(),
                input.music().volume(),
                offsetMs / 1000.0,
                subtitles,
                "video.mp4"),
            work,
            "music",
            properties.processTimeout(),
            context::isCancelRequested);
      }

      context.progress(98, "Saving the video");
      render.saveRender(projectId, context.jobId(), work.resolve("video.mp4"), srt, offsetMs, n, input.fingerprint());

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("scenes", n);
      out.put("durationMs", offsetMs);
      out.put("width", properties.width());
      out.put("height", properties.height());
      out.put("music", input.music() != null);
      return out;
    } catch (FfmpegRunner.Cancelled e) {
      return Map.of("cancelled", true);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      storage.deleteTree(work);
    }
  }
}
