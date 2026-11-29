package com.algocraft.codecraft.service.visual;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.algocraft.codecraft.config.AiProperties;
import com.algocraft.codecraft.config.ImageProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class OpenAiImageGenerationProviderTest {

  private static final ImageProperties.OpenAi IMAGES =
      new ImageProperties.OpenAi(
          "gpt-image-1", "1536x1024", "medium", new BigDecimal("0.04"), Duration.ofSeconds(30));
  private static final AiProperties.OpenAi OPENAI =
      new AiProperties.OpenAi(
          "sk-test", "https://api.openai.test/v1", "m", BigDecimal.ONE, BigDecimal.ONE, 100, Duration.ofSeconds(5));

  private MockRestServiceServer server;
  private OpenAiImageGenerationProvider provider;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    provider = new OpenAiImageGenerationProvider(IMAGES, OPENAI, builder, JsonMapper.builder().build());
  }

  @Test
  void requestsOneImageAndDecodesIt() {
    server
        .expect(requestTo("https://api.openai.test/v1/images/generations"))
        .andExpect(header("Authorization", "Bearer sk-test"))
        .andExpect(jsonPath("$.model").value("gpt-image-1"))
        .andExpect(jsonPath("$.size").value("1536x1024"))
        .andExpect(jsonPath("$.n").value(1))
        .andRespond(withSuccess("{\"data\":[{\"b64_json\":\"AQID\"}]}", MediaType.APPLICATION_JSON));

    var image = provider.generate("a bucket");
    assertThat(image.image()).containsExactly(1, 2, 3);
    assertThat(image.costUsd()).isEqualByComparingTo("0.04");
  }

  @Test
  void classifiesErrors() {
    server
        .expect(requestTo("https://api.openai.test/v1/images/generations"))
        .andRespond(
            withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"message\":\"Prompt rejected\",\"code\":\"moderation_blocked\"}}"));
    assertThatThrownBy(() -> provider.generate("x"))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("Prompt rejected");

    server.reset();
    server
        .expect(requestTo("https://api.openai.test/v1/images/generations"))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("{}"));
    assertThatThrownBy(() -> provider.generate("x")).isInstanceOf(AiProviderException.class);
  }

  @Test
  void needsKeyAndPrice() {
    var noPrice = new ImageProperties.OpenAi("gpt-image-1", "1536x1024", "medium", null, Duration.ofSeconds(1));
    assertThatThrownBy(
            () -> new OpenAiImageGenerationProvider(noPrice, OPENAI, RestClient.builder(), JsonMapper.builder().build()))
        .hasMessageContaining("OPENAI_IMAGE_PRICE_USD");
  }
}
