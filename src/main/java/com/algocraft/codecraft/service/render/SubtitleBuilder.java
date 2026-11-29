package com.algocraft.codecraft.service.render;

import com.algocraft.codecraft.model.WordTiming;
import java.util.ArrayList;
import java.util.List;

/**
 * SRT subtitles from per-word narration timings. Words are grouped into cues of at most two lines
 * (~42 characters each) and a few seconds, breaking early after sentence punctuation.
 */
public final class SubtitleBuilder {

  static final int MAX_CHARS = 84;
  static final long MAX_MS = 6000;

  private SubtitleBuilder() {}

  /** Words of one scene, and when the scene starts in the final video. */
  public record SceneWords(long offsetMs, List<WordTiming> words) {}

  record Cue(long startMs, long endMs, String text) {}

  public static String srt(List<SceneWords> scenes) {
    List<Cue> cues = cues(scenes);
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < cues.size(); i++) {
      Cue c = cues.get(i);
      out.append(i + 1)
          .append('\n')
          .append(time(c.startMs()))
          .append(" --> ")
          .append(time(c.endMs()))
          .append('\n')
          .append(twoLines(c.text()))
          .append("\n\n");
    }
    return out.toString();
  }

  static List<Cue> cues(List<SceneWords> scenes) {
    List<Cue> cues = new ArrayList<>();
    for (SceneWords scene : scenes) {
      StringBuilder text = new StringBuilder();
      long start = -1;
      long end = 0;
      for (WordTiming w : scene.words()) {
        long ws = scene.offsetMs() + w.startMs();
        long we = scene.offsetMs() + w.endMs();
        boolean full =
            start >= 0 && (text.length() + 1 + w.word().length() > MAX_CHARS || we - start > MAX_MS);
        if (full) {
          cues.add(new Cue(start, end, text.toString()));
          text.setLength(0);
          start = -1;
        }
        if (start < 0) {
          start = ws;
        } else {
          text.append(' ');
        }
        text.append(w.word());
        end = we;
        if (endsSentence(w.word()) && text.length() > 20) {
          cues.add(new Cue(start, end, text.toString()));
          text.setLength(0);
          start = -1;
        }
      }
      if (start >= 0) {
        cues.add(new Cue(start, end, text.toString()));
      }
    }
    return cues;
  }

  /** Splits a cue into two balanced lines at the space nearest the middle. */
  static String twoLines(String text) {
    if (text.length() <= MAX_CHARS / 2) {
      return text;
    }
    int mid = text.length() / 2;
    int left = text.lastIndexOf(' ', mid);
    int right = text.indexOf(' ', mid);
    int cut = left < 0 ? right : right < 0 ? left : (mid - left <= right - mid ? left : right);
    return cut < 0 ? text : text.substring(0, cut) + "\n" + text.substring(cut + 1);
  }

  private static boolean endsSentence(String word) {
    return word.endsWith(".") || word.endsWith("?") || word.endsWith("!");
  }

  static String time(long ms) {
    return String.format(
        "%02d:%02d:%02d,%03d", ms / 3_600_000, (ms / 60_000) % 60, (ms / 1000) % 60, ms % 1000);
  }
}
