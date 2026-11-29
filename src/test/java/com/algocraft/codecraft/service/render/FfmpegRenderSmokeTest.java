package com.algocraft.codecraft.service.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import com.algocraft.codecraft.config.RenderProperties;
import com.algocraft.codecraft.model.WordTiming;
import com.algocraft.codecraft.service.visual.CardRenderer;
import com.algocraft.codecraft.service.voice.FakeVoiceGenerationProvider;
import com.algocraft.codecraft.service.voice.SpeechRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the real FFmpeg (skipped when it is not installed): a still scene and a cross-faded scene,
 * joined with a subtitle track, then checked with ffprobe.
 */
class FfmpegRenderSmokeTest {

  static final RenderProperties SMALL =
      new RenderProperties(null, 320, 180, 10, "ultrafast", 30, "64k", 2, 300, 0.3, 0.2, true, Duration.ofMinutes(2));

  @TempDir Path work;

  @Test
  void rendersStillAndAnimatedScenesWithSubtitles() throws Exception {
    Optional<Path> ffmpeg = new FfmpegLocator(SMALL).ffmpeg();
    assumeThat(ffmpeg).as("FFmpeg installed").isPresent();
    FfmpegRunner runner = new FfmpegRunner();
    CardRenderer cards = new CardRenderer();

    Files.write(work.resolve("a.png"), cards.titleCard("Scene", "One", null, null).png());
    Files.write(work.resolve("b.png"), cards.codeCard("Two", "int x = 1;", "java").png());
    var voice = new FakeVoiceGenerationProvider(130).synthesize(
        new SpeechRequest("one two three four five six", null, null, null, null, null));
    Files.write(work.resolve("v.wav"), voice.audio());
    double seconds = (voice.durationMs() + SMALL.sceneGapMs()) / 1000.0;

    runner.run(ffmpeg.get(),
        RenderCommands.segment(SMALL, List.of(new RenderCommands.FrameInput("a.png", 0)), "v.wav", seconds, "s0.mp4"),
        work, "s0", SMALL.processTimeout(), () -> false);
    runner.run(ffmpeg.get(),
        RenderCommands.segment(SMALL,
            List.of(new RenderCommands.FrameInput("a.png", 0), new RenderCommands.FrameInput("b.png", seconds / 2)),
            "v.wav", seconds, "s1.mp4"),
        work, "s1", SMALL.processTimeout(), () -> false);

    long sceneMs = Math.round(seconds * 1000);
    String srt = SubtitleBuilder.srt(List.of(
        new SubtitleBuilder.SceneWords(0, voice.words()),
        new SubtitleBuilder.SceneWords(sceneMs, List.of(new WordTiming("second", 100, 600)))));
    Files.writeString(work.resolve("subs.srt"), srt, StandardCharsets.UTF_8);
    Files.writeString(work.resolve("list.txt"), "file 's0.mp4'\nfile 's1.mp4'\n");
    runner.run(ffmpeg.get(), RenderCommands.concat(SMALL, "list.txt", "subs.srt", "out.mp4"),
        work, "concat", SMALL.processTimeout(), () -> false);

    Path out = work.resolve("out.mp4");
    assertThat(Files.size(out)).isPositive();
    String probe = ffprobe(ffmpeg.get(), out);
    assertThat(probe).contains("codec_type=video", "codec_type=audio", "codec_type=subtitle", "width=320");
    double duration = Double.parseDouble(probe.replaceAll("(?s).*format_duration=([0-9.]+).*", "$1"));
    assertThat(duration).isBetween(2 * seconds - 0.3, 2 * seconds + 0.3);
  }

  @Test
  void mixesLoopedMusicUnderNarration() throws Exception {
    Optional<Path> ffmpeg = new FfmpegLocator(SMALL).ffmpeg();
    assumeThat(ffmpeg).as("FFmpeg installed").isPresent();
    FfmpegRunner runner = new FfmpegRunner();
    var voice = new FakeVoiceGenerationProvider(130).synthesize(
        new SpeechRequest("one two three four five six seven eight", null, null, null, null, null));
    var music = new FakeVoiceGenerationProvider(400).synthesize(
        new SpeechRequest("la la la", null, null, null, null, null));
    Files.write(work.resolve("v.wav"), voice.audio());
    Files.write(work.resolve("m.wav"), music.audio());
    Files.write(work.resolve("a.png"), new CardRenderer().titleCard("Scene", "One", null, null).png());
    double seconds = (voice.durationMs() + SMALL.sceneGapMs()) / 1000.0;
    runner.run(ffmpeg.get(),
        RenderCommands.segment(SMALL, List.of(new RenderCommands.FrameInput("a.png", 0)), "v.wav", seconds, "s0.mp4"),
        work, "s0", SMALL.processTimeout(), () -> false);
    Files.writeString(work.resolve("list.txt"), "file 's0.mp4'\n");
    runner.run(ffmpeg.get(), RenderCommands.concat(SMALL, "list.txt", null, "joined.mp4"),
        work, "concat", SMALL.processTimeout(), () -> false);
    // The music clip is shorter than the video, so it must loop.
    assertThat(music.durationMs() / 1000.0).isLessThan(seconds);
    runner.run(ffmpeg.get(),
        RenderCommands.mixMusic(SMALL, "joined.mp4", "m.wav", 0.2, seconds, null, "out.mp4"),
        work, "music", SMALL.processTimeout(), () -> false);

    String probe = ffprobe(ffmpeg.get(), work.resolve("out.mp4"));
    assertThat(probe).contains("codec_type=video", "codec_type=audio");
    double duration = Double.parseDouble(probe.replaceAll("(?s).*format_duration=([0-9.]+).*", "$1"));
    assertThat(duration).isBetween(seconds - 0.3, seconds + 0.3);
  }

  private static String ffprobe(Path ffmpeg, Path file) throws IOException, InterruptedException {
    String exe = ffmpeg.getFileName().toString().replace("ffmpeg", "ffprobe");
    Process p =
        new ProcessBuilder(
                ffmpeg.resolveSibling(exe).toString(),
                "-v", "error",
                "-show_entries", "stream=codec_type,width:format=duration",
                "-of", "default=noprint_wrappers=1",
                file.toString())
            .redirectErrorStream(true)
            .start();
    String text = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    p.waitFor(30, TimeUnit.SECONDS);
    return text.replace("duration=", "format_duration=");
  }
}
