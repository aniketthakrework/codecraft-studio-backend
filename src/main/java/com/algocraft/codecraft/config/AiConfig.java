package com.algocraft.codecraft.config;

import com.algocraft.codecraft.service.ai.FakeTextGenerationProvider;
import com.algocraft.codecraft.service.ai.OpenAiTextGenerationProvider;
import com.algocraft.codecraft.service.ai.TextGenerationProvider;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class AiConfig {

  private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

  /** Exactly one text provider is active, chosen by {@code codecraft.ai.text-provider}. */
  @Bean
  TextGenerationProvider textGenerationProvider(AiProperties properties, JsonMapper json) {
    TextGenerationProvider provider =
        switch (properties.textProvider()) {
          case FAKE -> new FakeTextGenerationProvider();
          case OPENAI -> {
            var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            var factory = new JdkClientHttpRequestFactory(http);
            factory.setReadTimeout(properties.openai().timeout());
            yield new OpenAiTextGenerationProvider(
                properties.openai(), RestClient.builder().requestFactory(factory), json);
          }
        };
    log.info("AI text provider: {} (model: {})", provider.name(), provider.model());
    return provider;
  }

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
