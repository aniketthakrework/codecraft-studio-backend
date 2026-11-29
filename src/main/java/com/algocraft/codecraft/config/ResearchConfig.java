package com.algocraft.codecraft.config;

import com.algocraft.codecraft.service.ai.TextGenerationProvider;
import com.algocraft.codecraft.service.research.FakeWebPageFetcher;
import com.algocraft.codecraft.service.research.HttpWebPageFetcher;
import com.algocraft.codecraft.service.research.SourcePolicy;
import com.algocraft.codecraft.service.research.WebPageFetcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class ResearchConfig {

  private static final Logger log = LoggerFactory.getLogger(ResearchConfig.class);

  /**
   * AUTO pairs the fetcher with the AI provider: canned pages for the canned (fake) AI, real pages
   * for a real model. Either can be forced with {@code RESEARCH_FETCHER}.
   */
  @Bean
  WebPageFetcher webPageFetcher(
      ResearchProperties properties,
      SourcePolicy policy,
      TextGenerationProvider provider,
      JsonMapper json) {
    boolean http =
        switch (properties.fetcher()) {
          case HTTP -> true;
          case FAKE -> false;
          case AUTO -> !provider.isFree();
        };
    log.info("Research page fetcher: {}", http ? "http" : "fake");
    return http ? new HttpWebPageFetcher(policy, properties) : new FakeWebPageFetcher(json);
  }
}
