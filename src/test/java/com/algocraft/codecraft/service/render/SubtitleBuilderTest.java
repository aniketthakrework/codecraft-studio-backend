package com.algocraft.codecraft.service.render;

import static org.assertj.core.api.Assertions.assertThat;

import com.algocraft.codecraft.model.WordTiming;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubtitleBuilderTest {

  @Test
  void writesNumberedCuesWithSceneOffsets() {
    String srt =
        SubtitleBuilder.srt(
            List.of(
                new SubtitleBuilder.SceneWords(
                    0, List.of(new WordTiming("Hello", 200, 600), new WordTiming("world.", 600, 1100))),
                new SubtitleBuilder.SceneWords(
                    61_500, List.of(new WordTiming("Next", 100, 400), new WordTiming("scene", 400, 900)))));

    assertThat(srt)
        .isEqualTo(
            """
            1
            00:00:00,200 --> 00:00:01,100
            Hello world.

            2
            00:01:01,600 --> 00:01:02,400
            Next scene

            """);
  }

  @Test
  void breaksLongNarrationIntoShortTwoLineCues() {
    List<WordTiming> words = new ArrayList<>();
    long t = 0;
    for (int i = 0; i < 60; i++) {
      words.add(new WordTiming("word" + i, t, t + 400));
      t += 400;
    }
    var cues = SubtitleBuilder.cues(List.of(new SubtitleBuilder.SceneWords(0, words)));

    assertThat(cues).allSatisfy(c -> {
      assertThat(c.text().length()).isLessThanOrEqualTo(SubtitleBuilder.MAX_CHARS);
      assertThat(c.endMs() - c.startMs()).isLessThanOrEqualTo(SubtitleBuilder.MAX_MS);
    });
    assertThat(cues.getFirst().startMs()).isZero();
    assertThat(cues.getLast().endMs()).isEqualTo(24_000);
    assertThat(SubtitleBuilder.twoLines("one two three four five six seven eight nine ten eleven"))
        .contains("\n");
  }

  @Test
  void splitsAfterSentences() {
    var cues =
        SubtitleBuilder.cues(
            List.of(
                new SubtitleBuilder.SceneWords(
                    0,
                    List.of(
                        new WordTiming("This", 0, 100),
                        new WordTiming("sentence", 100, 200),
                        new WordTiming("ends", 200, 300),
                        new WordTiming("here.", 300, 400),
                        new WordTiming("Another", 400, 500)))));
    assertThat(cues).extracting(SubtitleBuilder.Cue::text).containsExactly("This sentence ends here.", "Another");
  }

  @Test
  void formatsTimestamps() {
    assertThat(SubtitleBuilder.time(3_723_045)).isEqualTo("01:02:03,045");
  }
}
