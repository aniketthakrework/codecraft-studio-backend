package com.algocraft.codecraft.config;

import com.algocraft.codecraft.service.voice.ElevenLabsVoiceGenerationProvider;
import com.algocraft.codecraft.service.voice.FakeVoiceGenerationProvider;
import com.algocraft.codecraft.service.voice.VoiceGenerationProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class VoiceConfig {

  private static final Logger log = LoggerFactory.getLogger(VoiceConfig.class);

  /** Exactly one voice provider is active, chosen by {@code codecraft.voice.provider}. */
  @Bean
  VoiceGenerationProvider voiceGenerationProvider(
      VoiceProperties properties, ScriptProperties script, JsonMapper json) {
    VoiceGenerationProvider provider =
        switch (properties.provider()) {
          case FAKE -> new FakeVoiceGenerationProvider(script.wordsPerMinute());
          case ELEVENLABS -> {
            var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            var factory = new JdkClientHttpRequestFactory(http);
            factory.setReadTimeout(properties.elevenlabs().timeout());
            yield new ElevenLabsVoiceGenerationProvider(
                properties.elevenlabs(), RestClient.builder().requestFactory(factory), json);
          }
        };
    log.info("Voice provider: {} (model: {})", provider.name(), provider.model());
    return provider;
  }
}
