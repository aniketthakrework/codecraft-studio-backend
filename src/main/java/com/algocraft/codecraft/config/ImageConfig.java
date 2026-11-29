package com.algocraft.codecraft.config;

import com.algocraft.codecraft.service.visual.FakeImageGenerationProvider;
import com.algocraft.codecraft.service.visual.ImageGenerationProvider;
import com.algocraft.codecraft.service.visual.OpenAiImageGenerationProvider;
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
public class ImageConfig {

  private static final Logger log = LoggerFactory.getLogger(ImageConfig.class);

  /** Exactly one image provider is active, chosen by {@code codecraft.images.provider}. */
  @Bean
  ImageGenerationProvider imageGenerationProvider(
      ImageProperties properties, AiProperties ai, JsonMapper json) {
    ImageGenerationProvider provider =
        switch (properties.provider()) {
          case FAKE -> new FakeImageGenerationProvider();
          case OPENAI -> {
            var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            var factory = new JdkClientHttpRequestFactory(http);
            factory.setReadTimeout(properties.openai().timeout());
            yield new OpenAiImageGenerationProvider(
                properties.openai(), ai.openai(), RestClient.builder().requestFactory(factory), json);
          }
        };
    log.info("Image provider: {} (model: {})", provider.name(), provider.model());
    return provider;
  }
}
