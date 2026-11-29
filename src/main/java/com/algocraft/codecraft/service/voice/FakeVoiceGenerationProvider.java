package com.algocraft.codecraft.service.voice;

import com.algocraft.codecraft.model.WordTiming;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline stand-in for a real voice: a WAV file with one soft tone per word, paced at the
 * configured narration speed, so durations, playback and word timings behave like real narration.
 */
public class FakeVoiceGenerationProvider implements VoiceGenerationProvider {

  static final int SAMPLE_RATE = 8000;
  private static final int LEAD_MS = 200;
  private static final int TAIL_MS = 300;
  private static final double TONE_HZ = 330;

  private final int wordsPerMinute;

  public FakeVoiceGenerationProvider(int wordsPerMinute) {
    this.wordsPerMinute = wordsPerMinute;
  }

  @Override
  public String name() {
    return "fake";
  }

  @Override
  public String model() {
    return "fake-tts";
  }

  @Override
  public boolean isFree() {
    return true;
  }

  @Override
  public SpeechResult synthesize(SpeechRequest request) {
    String[] words = request.text().strip().split("\\s+");
    double speed = request.settings() == null ? 1.0 : request.settings().speed();
    long msPerWord = Math.round(60_000.0 / (wordsPerMinute * speed));
    List<WordTiming> timings = new ArrayList<>();
    long t = LEAD_MS;
    for (String word : words) {
      timings.add(new WordTiming(word, t, t + msPerWord));
      t += msPerWord;
    }
    long durationMs = t + TAIL_MS;
    return new SpeechResult(
        wav(timings, durationMs),
        "audio/wav",
        "wav",
        durationMs,
        timings,
        model(),
        request.text().length(),
        BigDecimal.ZERO);
  }

  /** 16-bit mono PCM: a short faded tone at the start of each word, silence otherwise. */
  static byte[] wav(List<WordTiming> words, long durationMs) {
    int samples = (int) (SAMPLE_RATE * durationMs / 1000);
    short[] pcm = new short[samples];
    for (WordTiming w : words) {
      int start = (int) (SAMPLE_RATE * w.startMs() / 1000);
      int length = Math.min((int) (SAMPLE_RATE * (w.endMs() - w.startMs()) / 1000) / 2, samples - start);
      for (int i = 0; i < length; i++) {
        double envelope = Math.sin(Math.PI * i / length); // fade in and out, no clicks
        pcm[start + i] =
            (short) (2500 * envelope * Math.sin(2 * Math.PI * TONE_HZ * i / SAMPLE_RATE));
      }
    }
    ByteBuffer data = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN);
    for (short s : pcm) {
      data.putShort(s);
    }
    ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
    header.put("RIFF".getBytes()).putInt(36 + samples * 2).put("WAVE".getBytes());
    header.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1);
    header.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort((short) 2).putShort((short) 16);
    header.put("data".getBytes()).putInt(samples * 2);
    ByteArrayOutputStream out = new ByteArrayOutputStream(44 + samples * 2);
    out.writeBytes(header.array());
    out.writeBytes(data.array());
    return out.toByteArray();
  }
}
