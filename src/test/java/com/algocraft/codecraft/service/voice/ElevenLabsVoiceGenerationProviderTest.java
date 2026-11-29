package com.algocraft.codecraft.service.voice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.algocraft.codecraft.config.VoiceProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.model.VoiceSettings;
import com.algocraft.codecraft.model.WordTiming;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class ElevenLabsVoiceGenerationProviderTest {

  private static final VoiceProperties.ElevenLabs CONFIG =
      new VoiceProperties.ElevenLabs(
          "xi-test",
          "https://api.elevenlabs.test",
          "default-voice",
          "eleven_multilingual_v2",
          "mp3_44100_128",
          new BigDecimal("0.30"),
          Duration.ofSeconds(30));

  private static final String URL =
      "https://api.elevenlabs.test/v1/text-to-speech/%s/with-timestamps?output_format=mp3_44100_128";

  private MockRestServiceServer server;
  private ElevenLabsVoiceGenerationProvider provider;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    provider = new ElevenLabsVoiceGenerationProvider(CONFIG, builder, JsonMapper.builder().build());
  }

  @Test
  void sendsTextVoiceAndSettingsAndParsesAudioTimingsAndCost() {
    String audio = Base64.getEncoder().encodeToString(new byte[] {1, 2, 3});
    server
        .expect(requestTo(URL.formatted("voice-123")))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("xi-api-key", "xi-test"))
        .andExpect(jsonPath("$.text").value("Hi there"))
        .andExpect(jsonPath("$.model_id").value("eleven_multilingual_v2"))
        .andExpect(jsonPath("$.voice_settings.stability").value(0.5))
        .andExpect(jsonPath("$.voice_settings.speed").value(1.0))
        .andExpect(jsonPath("$.previous_text").value("Before."))
        .andExpect(jsonPath("$.next_text").doesNotExist())
        .andRespond(
            withSuccess(
                """
                {"audio_base64": "%s",
                 "alignment": {
                   "characters": ["H","i"," ","t","h","e","r","e"],
                   "character_start_times_seconds": [0.0,0.1,0.2,0.3,0.35,0.4,0.45,0.5],
                   "character_end_times_seconds":   [0.1,0.2,0.3,0.35,0.4,0.45,0.5,0.62]}}
                """
                    .formatted(audio),
                MediaType.APPLICATION_JSON));

    SpeechResult r =
        provider.synthesize(
            new SpeechRequest("Hi there", "Before.", null, "voice-123", null, VoiceSettings.DEFAULT));

    assertThat(r.audio()).containsExactly(1, 2, 3);
    assertThat(r.mimeType()).isEqualTo("audio/mpeg");
    assertThat(r.words())
        .containsExactly(new WordTiming("Hi", 0, 200), new WordTiming("there", 300, 620));
    assertThat(r.durationMs()).isEqualTo(620);
    assertThat(r.characters()).isEqualTo(8);
    assertThat(r.costUsd()).isEqualByComparingTo("0.0024"); // 8 chars × $0.30 / 1000
    server.verify();
  }

  @Test
  void fallsBackToTheConfiguredVoice() {
    server
        .expect(requestTo(URL.formatted("default-voice")))
        .andRespond(
            withSuccess(
                "{\"audio_base64\":\"AQ==\",\"alignment\":{\"characters\":[]}}",
                MediaType.APPLICATION_JSON));
    provider.synthesize(new SpeechRequest("x", null, null, null, null, null));
    server.verify();
  }

  @Test
  void classifiesErrors() {
    server
        .expect(requestTo(URL.formatted("v")))
        .andRespond(
            withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"detail\":{\"status\":\"invalid_api_key\",\"message\":\"Invalid key\"}}"));
    assertThatThrownBy(() -> provider.synthesize(speech()))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("Invalid key");

    server.reset();
    server
        .expect(requestTo(URL.formatted("v")))
        .andRespond(
            withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"detail\":{\"status\":\"too_many_concurrent_requests\",\"message\":\"Slow down\"}}"));
    assertThatThrownBy(() -> provider.synthesize(speech())).isInstanceOf(AiProviderException.class);

    server.reset();
    server
        .expect(requestTo(URL.formatted("v")))
        .andRespond(
            withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"detail\":{\"status\":\"quota_exceeded\",\"message\":\"No credits\"}}"));
    assertThatThrownBy(() -> provider.synthesize(speech()))
        .isInstanceOf(AiConfigurationException.class);
  }

  @Test
  void refusesToStartWithoutKeyOrPrice() {
    var incomplete =
        new VoiceProperties.ElevenLabs(
            "", "https://x", null, "m", "mp3_44100_128", null, Duration.ofSeconds(1));
    assertThatThrownBy(
            () ->
                new ElevenLabsVoiceGenerationProvider(
                    incomplete, RestClient.builder(), JsonMapper.builder().build()))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("ELEVENLABS_API_KEY")
        .hasMessageContaining("ELEVENLABS_PRICE_PER_1K_CHARS");
  }

  private static SpeechRequest speech() {
    return new SpeechRequest("x", null, null, "v", null, null);
  }
}
