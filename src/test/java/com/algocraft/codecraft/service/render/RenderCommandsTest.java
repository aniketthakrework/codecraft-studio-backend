package com.algocraft.codecraft.service.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.algocraft.codecraft.config.RenderProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class RenderCommandsTest {

  static final RenderProperties PROPS =
      new RenderProperties(null, 1920, 1080, 30, "veryfast", 20, "192k", 2, 400, 0.5, 0.0, true, Duration.ofMinutes(5));

  @Test
  void crossfadeTimelineEndsExactlyAtTheSceneDuration() {
    // Frames fully visible at 0 s, 4 s and 7.5 s in a 10 s scene, 0.5 s fades.
    var t = RenderCommands.timeline(List.of(0.0, 4.0, 7.5), 10.0, 0.5);

    assertThat(t.fade()).isEqualTo(0.5);
    assertThat(t.fadeOffsets()).containsExactly(3.5, 7.0);
    // input 0: 0 → 4 ; input 1: 3.5 → 7.5 ; input 2: 7.0 → 10
    assertThat(t.inputSeconds().get(0)).isCloseTo(4.0, within(1e-9));
    assertThat(t.inputSeconds().get(1)).isCloseTo(4.0, within(1e-9));
    assertThat(t.inputSeconds().get(2)).isCloseTo(3.0, within(1e-9));
    // xfade output length = last offset + last input length.
    assertThat(t.fadeOffsets().getLast() + t.inputSeconds().getLast()).isCloseTo(10.0, within(1e-9));
  }

  @Test
  void fadesShrinkWhenFramesAreClose() {
    var t = RenderCommands.timeline(List.of(0.0, 0.4, 5.0), 6.0, 0.5);
    assertThat(t.fade()).isCloseTo(0.2, within(1e-9));
  }

  @Test
  void stillSceneIsOneLoopedInputWithoutXfade() {
    List<String> args =
        RenderCommands.segment(
            PROPS, List.of(new RenderCommands.FrameInput("f0.png", 0)), "a.wav", 12.5, "seg-000.mp4");
    String graph = args.get(args.indexOf("-filter_complex") + 1);

    assertThat(args).containsSubsequence("-loop", "1", "-framerate", "30", "-t", "12.500", "-i", "f0.png");
    assertThat(args).containsSubsequence("-i", "a.wav");
    assertThat(graph).doesNotContain("xfade").contains("[1:a]aresample=48000").contains("apad");
    assertThat(args).containsSubsequence("-map", "[f0]", "-map", "[a]", "-t", "12.500");
    assertThat(args).containsSubsequence("-threads", "2");
    assertThat(args.getLast()).isEqualTo("seg-000.mp4");
  }

  @Test
  void animationChainsXfades() {
    List<String> args =
        RenderCommands.segment(
            PROPS,
            List.of(
                new RenderCommands.FrameInput("f0.png", 0),
                new RenderCommands.FrameInput("f1.png", 4),
                new RenderCommands.FrameInput("f2.png", 7.5)),
            "a.wav",
            10,
            "seg.mp4");
    String graph = args.get(args.indexOf("-filter_complex") + 1);
    assertThat(graph)
        .contains("[f0][f1]xfade=transition=fade:duration=0.500:offset=3.500[x1]")
        .contains("[x1][f2]xfade=transition=fade:duration=0.500:offset=7.000[x2]")
        .contains("[3:a]");
    assertThat(args).containsSubsequence("-map", "[x2]");
  }

  @Test
  void sceneFadesWrapTheFinalVideoLabel() {
    var withFades =
        new RenderProperties(null, 1920, 1080, 30, "veryfast", 20, "192k", 2, 400, 0.5, 0.2, true, Duration.ofMinutes(5));
    List<String> args =
        RenderCommands.segment(
            withFades, List.of(new RenderCommands.FrameInput("f0.png", 0)), "a.wav", 10, "seg.mp4");
    String graph = args.get(args.indexOf("-filter_complex") + 1);
    assertThat(graph).contains("[f0]fade=t=in:st=0:d=0.200,fade=t=out:st=9.800:d=0.200[v]");
    assertThat(args).containsSubsequence("-map", "[v]");
  }

  @Test
  void musicIsLoopedFadedAndDuckedUnderTheNarration() {
    List<String> args = RenderCommands.mixMusic(PROPS, "joined.mp4", "music.mp3", 0.15, 120, "subs.srt", "video.mp4");
    String graph = args.get(args.indexOf("-filter_complex") + 1);
    assertThat(args).containsSubsequence("-i", "joined.mp4", "-stream_loop", "-1", "-i", "music.mp3", "-i", "subs.srt");
    assertThat(graph)
        .contains("volume=0.150")
        .contains("afade=t=out:st=117.000:d=3.000")
        .contains("[bg][key]sidechaincompress")
        .contains("amix=inputs=2:duration=first");
    assertThat(args).containsSubsequence("-map", "0:v", "-map", "[a]", "-map", "2:s");
    assertThat(args).containsSubsequence("-c:v", "copy", "-c:a", "aac");
  }

  @Test
  void concatCopiesStreamsAndAddsSubtitles() {
    assertThat(RenderCommands.concat(PROPS, "list.txt", "subs.srt", "out.mp4"))
        .containsSubsequence("-f", "concat", "-safe", "0", "-i", "list.txt", "-i", "subs.srt")
        .containsSubsequence("-map", "1:s", "-c:s", "mov_text")
        .containsSubsequence("-c:v", "copy", "-c:a", "copy", "-movflags", "+faststart", "out.mp4");
    assertThat(RenderCommands.concat(PROPS, "list.txt", null, "out.mp4")).doesNotContain("mov_text");
  }
}
