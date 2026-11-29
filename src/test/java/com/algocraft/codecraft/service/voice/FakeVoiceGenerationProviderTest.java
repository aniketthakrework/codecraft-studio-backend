package com.algocraft.codecraft.service.voice;

import static org.assertj.core.api.Assertions.assertThat;

import com.algocraft.codecraft.model.VoiceSettings;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FakeVoiceGenerationProviderTest {

  private final FakeVoiceGenerationProvider provider = new FakeVoiceGenerationProvider(120);

  @Test
  void producesAPlayableWavPacedLikeSpeech() {
    SpeechResult r = provider.synthesize(request("one two three four", VoiceSettings.DEFAULT));

    // 4 words at 120 wpm = 500 ms each, plus 200 ms lead and 300 ms tail.
    assertThat(r.durationMs()).isEqualTo(2500);
    assertThat(r.words()).hasSize(4);
    assertThat(r.words().getFirst().startMs()).isEqualTo(200);
    assertThat(r.words().getLast().endMs()).isEqualTo(2200);
    assertThat(r.mimeType()).isEqualTo("audio/wav");
    assertThat(r.costUsd()).isEqualByComparingTo(BigDecimal.ZERO);

    byte[] wav = r.audio();
    assertThat(new String(wav, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("RIFF");
    assertThat(new String(wav, 8, 4, StandardCharsets.US_ASCII)).isEqualTo("WAVE");
    ByteBuffer header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
    assertThat(header.getInt(24)).isEqualTo(FakeVoiceGenerationProvider.SAMPLE_RATE);
    int dataBytes = header.getInt(40);
    assertThat(dataBytes).isEqualTo(FakeVoiceGenerationProvider.SAMPLE_RATE * 2 * 25 / 10);
    assertThat(wav).hasSize(44 + dataBytes);
  }

  @Test
  void fasterSpeedShortensTheAudio() {
    long normal = provider.synthesize(request("a b c d e f", VoiceSettings.DEFAULT)).durationMs();
    long fast =
        provider
            .synthesize(request("a b c d e f", new VoiceSettings(0.5, 0.75, 0, 1.2, true)))
            .durationMs();
    assertThat(fast).isLessThan(normal);
  }

  private static SpeechRequest request(String text, VoiceSettings settings) {
    return new SpeechRequest(text, null, null, null, null, settings);
  }
}
