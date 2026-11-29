package com.algocraft.codecraft.service.voice;

import com.algocraft.codecraft.config.VoiceProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.model.VoiceSettings;
import com.algocraft.codecraft.model.WordTiming;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ElevenLabs text-to-speech via the {@code with-timestamps} endpoint, which returns the audio and
 * per-character timings (turned into word timings for subtitles). The key is never logged.
 */
public class ElevenLabsVoiceGenerationProvider implements VoiceGenerationProvider {

  private static final Logger log = LoggerFactory.getLogger(ElevenLabsVoiceGenerationProvider.class);
  private static final BigDecimal ONE_THOUSAND = BigDecimal.valueOf(1000);

  private final VoiceProperties.ElevenLabs config;
  private final RestClient client;
  private final JsonMapper json;

  public ElevenLabsVoiceGenerationProvider(
      VoiceProperties.ElevenLabs config, RestClient.Builder builder, JsonMapper json) {
    validate(config);
    this.config = config;
    this.json = json;
    this.client = builder.baseUrl(config.baseUrl()).defaultHeader("xi-api-key", config.apiKey()).build();
  }

  @Override
  public String name() {
    return "elevenlabs";
  }

  @Override
  public String model() {
    return config.model();
  }

  @Override
  public SpeechResult synthesize(SpeechRequest request) {
    String voiceId = blank(request.voiceId()) ? config.defaultVoiceId() : request.voiceId();
    if (blank(voiceId)) {
      throw new AiConfigurationException(
          "No ElevenLabs voice: set a voice id on the voice profile or ELEVENLABS_VOICE_ID");
    }
    String model = blank(request.modelId()) ? config.model() : request.modelId();
    VoiceSettings s = request.settings() == null ? VoiceSettings.DEFAULT : request.settings();

    Map<String, Object> body = new HashMap<>();
    body.put("text", request.text());
    body.put("model_id", model);
    body.put(
        "voice_settings",
        Map.of(
            "stability", s.stability(),
            "similarity_boost", s.similarityBoost(),
            "style", s.style(),
            "use_speaker_boost", s.speakerBoost(),
            "speed", s.speed()));
    if (!blank(request.previousText())) {
      body.put("previous_text", request.previousText());
    }
    if (!blank(request.nextText())) {
      body.put("next_text", request.nextText());
    }

    HttpResult response = post(voiceId, json.writeValueAsString(body));
    if (response.status() >= 400) {
      throw classifyError(response);
    }
    return parse(response.body(), model, request.text().length());
  }

  private HttpResult post(String voiceId, String body) {
    try {
      return client
          .post()
          .uri(
              "/v1/text-to-speech/{voiceId}/with-timestamps?output_format={format}",
              voiceId,
              config.outputFormat())
          .contentType(MediaType.APPLICATION_JSON)
          .accept(MediaType.APPLICATION_JSON)
          .body(body)
          .exchange(
              (req, res) ->
                  new HttpResult(
                      res.getStatusCode().value(),
                      new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    } catch (ResourceAccessException e) {
      throw new AiProviderException("ElevenLabs request failed: " + e.getMessage(), e);
    }
  }

  private SpeechResult parse(String body, String model, int characters) {
    JsonNode root;
    try {
      root = json.readTree(body);
    } catch (JacksonException e) {
      throw new AiProviderException("ElevenLabs returned a non-JSON response", e);
    }
    String audio = root.path("audio_base64").asString("");
    if (audio.isEmpty()) {
      throw new AiProviderException("ElevenLabs returned no audio");
    }
    List<WordTiming> words = words(root.path("alignment"));
    long durationMs = words.isEmpty() ? 0 : words.getLast().endMs();
    return new SpeechResult(
        Base64.getDecoder().decode(audio),
        "audio/mpeg",
        "mp3",
        durationMs,
        words,
        model,
        characters,
        cost(characters));
  }

  /** Groups per-character timings into words (characters separated by whitespace). */
  static List<WordTiming> words(JsonNode alignment) {
    JsonNode chars = alignment.path("characters");
    JsonNode starts = alignment.path("character_start_times_seconds");
    JsonNode ends = alignment.path("character_end_times_seconds");
    List<WordTiming> words = new ArrayList<>();
    StringBuilder word = new StringBuilder();
    long start = 0;
    long end = 0;
    for (int i = 0; i < chars.size(); i++) {
      String c = chars.get(i).asString("");
      if (c.isBlank()) {
        if (!word.isEmpty()) {
          words.add(new WordTiming(word.toString(), start, end));
          word.setLength(0);
        }
        continue;
      }
      if (word.isEmpty()) {
        start = Math.round(starts.path(i).asDouble(0) * 1000);
      }
      word.append(c);
      end = Math.round(ends.path(i).asDouble(0) * 1000);
    }
    if (!word.isEmpty()) {
      words.add(new WordTiming(word.toString(), start, end));
    }
    return words;
  }

  private RuntimeException classifyError(HttpResult response) {
    String code = "";
    String message = response.body();
    try {
      JsonNode detail = json.readTree(response.body()).path("detail");
      if (detail.isObject()) {
        code = detail.path("status").asString("");
        message = detail.path("message").asString(message);
      } else if (detail.isString()) {
        message = detail.asString();
      }
    } catch (JacksonException ignored) {
      // keep raw body
    }
    String text = "ElevenLabs HTTP %d: %s".formatted(response.status(), message);
    log.warn("{} (status={})", text, code);
    int status = response.status();
    if (status == 401 || status == 403) {
      return new AiConfigurationException("ElevenLabs rejected the API key or plan. " + text);
    }
    if (code.contains("quota")) {
      return new AiConfigurationException("ElevenLabs character quota is used up. " + text);
    }
    if (status == 429 || status == 408 || status >= 500) {
      return new AiProviderException(text);
    }
    return new AiConfigurationException(text);
  }

  BigDecimal cost(long characters) {
    return config
        .pricePerThousandCharactersUsd()
        .multiply(BigDecimal.valueOf(characters))
        .divide(ONE_THOUSAND, 6, RoundingMode.HALF_UP);
  }

  private static void validate(VoiceProperties.ElevenLabs c) {
    StringBuilder missing = new StringBuilder();
    if (blank(c.apiKey())) missing.append(" ELEVENLABS_API_KEY");
    if (c.pricePerThousandCharactersUsd() == null) missing.append(" ELEVENLABS_PRICE_PER_1K_CHARS");
    if (!missing.isEmpty()) {
      throw new AiConfigurationException(
          "VOICE_PROVIDER=elevenlabs but these settings are missing:" + missing);
    }
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  private record HttpResult(int status, String body) {}
}
