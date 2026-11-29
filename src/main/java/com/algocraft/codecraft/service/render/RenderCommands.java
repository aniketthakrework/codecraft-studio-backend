package com.algocraft.codecraft.service.render;

import com.algocraft.codecraft.config.RenderProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds FFmpeg argument lists. Every scene becomes a segment with identical encoding settings,
 * so the segments can be joined without re-encoding.
 */
public final class RenderCommands {

  private RenderCommands() {}

  /**
   * @param fileName frame file, relative to the working folder
   * @param startSeconds when the frame is fully visible, from the start of the scene
   */
  public record FrameInput(String fileName, double startSeconds) {}

  /** How long each frame input must last so that a chain of cross-fades ends at the duration. */
  public record Timeline(List<Double> inputSeconds, List<Double> fadeOffsets, double fade) {}

  /**
   * Frame k (k ≥ 1) fades in over {@code fade} seconds, finishing at its start time. With xfade,
   * output length = offset + length of the incoming input, so input k must last from its fade
   * offset until the next fade offset (or the end) — see the tests for worked numbers.
   */
  public static Timeline timeline(List<Double> starts, double durationSeconds, double crossfade) {
    int n = starts.size();
    double fade = crossfade;
    for (int k = 1; k < n; k++) {
      fade = Math.min(fade, (starts.get(k) - starts.get(k - 1)) / 2);
    }
    if (n > 1) {
      fade = Math.min(fade, (durationSeconds - starts.get(n - 1)) / 2);
    }
    fade = Math.max(fade, 0.04);
    List<Double> offsets = new ArrayList<>();
    for (int k = 1; k < n; k++) {
      offsets.add(starts.get(k) - fade);
    }
    List<Double> lengths = new ArrayList<>();
    for (int k = 0; k < n; k++) {
      double from = k == 0 ? 0 : offsets.get(k - 1);
      double to = k == n - 1 ? durationSeconds : offsets.get(k) + fade;
      lengths.add(to - from);
    }
    return new Timeline(lengths, offsets, fade);
  }

  /** One scene: still or cross-faded frames over its narration, padded with silence. */
  public static List<String> segment(
      RenderProperties p,
      List<FrameInput> frames,
      String audioFile,
      double durationSeconds,
      String outputFile) {
    Timeline t =
        timeline(frames.stream().map(FrameInput::startSeconds).toList(), durationSeconds, p.crossfadeSeconds());
    List<String> args = new ArrayList<>(base(p));
    for (int k = 0; k < frames.size(); k++) {
      args.addAll(
          List.of(
              "-loop", "1",
              "-framerate", String.valueOf(p.fps()),
              "-t", num(t.inputSeconds().get(k)),
              "-i", frames.get(k).fileName()));
    }
    args.addAll(List.of("-i", audioFile));

    StringBuilder graph = new StringBuilder();
    for (int k = 0; k < frames.size(); k++) {
      graph
          .append('[')
          .append(k)
          .append(":v]scale=")
          .append(p.width())
          .append(':')
          .append(p.height())
          .append(":force_original_aspect_ratio=decrease,pad=")
          .append(p.width())
          .append(':')
          .append(p.height())
          .append(":(ow-iw)/2:(oh-ih)/2:color=0x0f1117,setsar=1,fps=")
          .append(p.fps())
          .append(",format=yuv420p,settb=AVTB[f")
          .append(k)
          .append("];");
    }
    String last = "f0";
    for (int k = 1; k < frames.size(); k++) {
      String out = "x" + k;
      graph
          .append('[')
          .append(last)
          .append("][f")
          .append(k)
          .append("]xfade=transition=fade:duration=")
          .append(num(t.fade()))
          .append(":offset=")
          .append(num(t.fadeOffsets().get(k - 1)))
          .append('[')
          .append(out)
          .append("];");
      last = out;
    }
    double sceneFade = Math.min(p.sceneFadeSeconds(), durationSeconds / 4);
    if (sceneFade > 0) {
      graph
          .append('[')
          .append(last)
          .append("]fade=t=in:st=0:d=")
          .append(num(sceneFade))
          .append(",fade=t=out:st=")
          .append(num(durationSeconds - sceneFade))
          .append(":d=")
          .append(num(sceneFade))
          .append("[v];");
      last = "v";
    }
    graph
        .append('[')
        .append(frames.size())
        .append(":a]aresample=48000,aformat=channel_layouts=stereo,apad[a]");

    args.addAll(
        List.of(
            "-filter_complex", graph.toString(),
            "-map", "[" + last + "]",
            "-map", "[a]",
            "-t", num(durationSeconds),
            "-c:v", "libx264",
            "-preset", p.preset(),
            "-crf", String.valueOf(p.crf()),
            "-pix_fmt", "yuv420p",
            "-r", String.valueOf(p.fps()),
            "-g", String.valueOf(p.fps() * 2),
            "-c:a", "aac",
            "-b:a", p.audioBitrate(),
            "-ar", "48000",
            "-ac", "2",
            outputFile));
    return args;
  }

  /** Joins the segments (no re-encode) and adds the subtitle track when given. */
  public static List<String> concat(
      RenderProperties p, String listFile, String subtitlesFile, String outputFile) {
    List<String> args = new ArrayList<>(base(p));
    args.addAll(List.of("-f", "concat", "-safe", "0", "-i", listFile));
    if (subtitlesFile != null) {
      args.addAll(List.of("-i", subtitlesFile));
    }
    args.addAll(List.of("-map", "0:v", "-map", "0:a"));
    if (subtitlesFile != null) {
      args.addAll(List.of("-map", "1:s", "-c:s", "mov_text", "-metadata:s:s:0", "language=eng"));
    }
    args.addAll(List.of("-c:v", "copy", "-c:a", "copy", "-movflags", "+faststart", outputFile));
    return args;
  }

  /**
   * Adds looped background music under the narration of a joined video: the music fades in and
   * out, and a sidechain compressor keyed on the narration lowers it while someone is speaking.
   * Video is copied; audio is re-encoded.
   *
   * @param volume music level before ducking, 0–1
   */
  public static List<String> mixMusic(
      RenderProperties p,
      String videoFile,
      String musicFile,
      double volume,
      double durationSeconds,
      String subtitlesFile,
      String outputFile) {
    List<String> args = new ArrayList<>(base(p));
    args.addAll(List.of("-i", videoFile, "-stream_loop", "-1", "-i", musicFile));
    if (subtitlesFile != null) {
      args.addAll(List.of("-i", subtitlesFile));
    }
    double fadeOut = Math.min(3, durationSeconds / 4);
    String graph =
        "[0:a]asplit=2[narr][key];"
            + "[1:a]aresample=48000,aformat=channel_layouts=stereo,volume="
            + num(volume)
            + ",afade=t=in:st=0:d="
            + num(Math.min(2, durationSeconds / 4))
            + ",afade=t=out:st="
            + num(durationSeconds - fadeOut)
            + ":d="
            + num(fadeOut)
            + "[bg];"
            + "[bg][key]sidechaincompress=threshold=0.03:ratio=6:attack=15:release=350[duck];"
            + "[narr][duck]amix=inputs=2:duration=first:dropout_transition=0:normalize=0[a]";
    args.addAll(List.of("-filter_complex", graph, "-map", "0:v", "-map", "[a]"));
    if (subtitlesFile != null) {
      args.addAll(List.of("-map", "2:s", "-c:s", "mov_text", "-metadata:s:s:0", "language=eng"));
    }
    args.addAll(
        List.of(
            "-t", num(durationSeconds),
            "-c:v", "copy",
            "-c:a", "aac",
            "-b:a", p.audioBitrate(),
            "-ar", "48000",
            "-ac", "2",
            "-movflags", "+faststart",
            outputFile));
    return args;
  }

  /** Decodes the first seconds of a file; fails when it is not readable audio. */
  public static List<String> probeAudio(String file) {
    return List.of(
        "-hide_banner", "-nostdin", "-v", "error", "-i", file, "-vn", "-t", "3", "-f", "null", "-");
  }

  private static List<String> base(RenderProperties p) {
    return List.of(
        "-hide_banner", "-nostdin", "-y", "-loglevel", "error", "-threads", String.valueOf(p.threads()));
  }

  static String num(double seconds) {
    return String.format(Locale.ROOT, "%.3f", seconds);
  }
}
