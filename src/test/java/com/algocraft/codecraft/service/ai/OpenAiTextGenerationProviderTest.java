package com.algocraft.codecraft.service.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.algocraft.codecraft.config.AiProperties;
import com.algocraft.codecraft.exception.AiConfigurationException;
import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.exception.NonRetryableException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class OpenAiTextGenerationProviderTest {

  private static final AiProperties.OpenAi CONFIG =
      new AiProperties.OpenAi(
          "sk-test",
          "https://api.openai.test/v1",
          "test-model",
          new BigDecimal("2.00"),
          new BigDecimal("8.00"),
          1000,
          Duration.ofSeconds(30));

  private static final StructuredPrompt PROMPT =
      new StructuredPrompt(
          "ai.health-check",
          "system text",
          "user text",
          "health_check",
          Map.of("type", "object", "additionalProperties", false));

  private MockRestServiceServer server;
  private OpenAiTextGenerationProvider provider;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    provider = new OpenAiTextGenerationProvider(CONFIG, builder, JsonMapper.builder().build());
  }

  @Test
  void sendsStructuredOutputRequestAndParsesUsageAndCost() {
    server
        .expect(requestTo("https://api.openai.test/v1/chat/completions"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer sk-test"))
        .andExpect(jsonPath("$.model").value("test-model"))
        .andExpect(jsonPath("$.messages[0].role").value("system"))
        .andExpect(jsonPath("$.messages[1].content").value("user text"))
        .andExpect(jsonPath("$.response_format.type").value("json_schema"))
        .andExpect(jsonPath("$.response_format.json_schema.strict").value(true))
        .andExpect(jsonPath("$.response_format.json_schema.name").value("health_check"))
        .andExpect(jsonPath("$.max_completion_tokens").value(1000))
        .andRespond(
            withSuccess(
                """
                {"model":"test-model-2026","choices":[{"finish_reason":"stop",
                  "message":{"role":"assistant","content":"{\\"status\\":\\"ok\\"}","refusal":null}}],
                 "usage":{"prompt_tokens":1000,"completion_tokens":500}}
                """,
                MediaType.APPLICATION_JSON));

    StructuredCompletion completion = provider.generate(PROMPT);

    assertThat(completion.json()).isEqualTo("{\"status\":\"ok\"}");
    assertThat(completion.model()).isEqualTo("test-model-2026");
    assertThat(completion.inputTokens()).isEqualTo(1000);
    assertThat(completion.outputTokens()).isEqualTo(500);
    // 1000 * $2/M + 500 * $8/M = 0.002 + 0.004
    assertThat(completion.costUsd()).isEqualByComparingTo("0.006");
    server.verify();
  }

  @Test
  void rateLimitIsRetryable() {
    respondError(HttpStatus.TOO_MANY_REQUESTS, "rate_limit_exceeded");
    assertThatThrownBy(() -> provider.generate(PROMPT)).isInstanceOf(AiProviderException.class);
  }

  @Test
  void exhaustedQuotaIsPermanent() {
    respondError(HttpStatus.TOO_MANY_REQUESTS, "insufficient_quota");
    assertThatThrownBy(() -> provider.generate(PROMPT))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("quota");
  }

  @Test
  void badKeyIsPermanent() {
    respondError(HttpStatus.UNAUTHORIZED, "invalid_api_key");
    assertThatThrownBy(() -> provider.generate(PROMPT))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("API key");
  }

  @Test
  void serverErrorIsRetryable() {
    respondError(HttpStatus.SERVICE_UNAVAILABLE, "server_error");
    assertThatThrownBy(() -> provider.generate(PROMPT)).isInstanceOf(AiProviderException.class);
  }

  @Test
  void refusalIsPermanent() {
    respondChoice("{\"role\":\"assistant\",\"content\":null,\"refusal\":\"I can't help\"}", "stop");
    assertThatThrownBy(() -> provider.generate(PROMPT))
        .isInstanceOf(NonRetryableException.class)
        .hasMessageContaining("refused");
  }

  @Test
  void truncatedOutputIsPermanent() {
    respondChoice("{\"role\":\"assistant\",\"content\":\"{\\\"sta\",\"refusal\":null}", "length");
    assertThatThrownBy(() -> provider.generate(PROMPT))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("max-output-tokens");
  }

  @Test
  void missingConfigurationFailsFast() {
    var incomplete =
        new AiProperties.OpenAi(
            "", "https://api.openai.test/v1", null, null, null, 1000, Duration.ofSeconds(30));
    assertThatThrownBy(
            () ->
                new OpenAiTextGenerationProvider(
                    incomplete, RestClient.builder(), JsonMapper.builder().build()))
        .isInstanceOf(AiConfigurationException.class)
        .hasMessageContaining("OPENAI_API_KEY")
        .hasMessageContaining("OPENAI_MODEL")
        .hasMessageContaining("OPENAI_INPUT_PRICE_PER_MILLION");
  }

  private void respondError(HttpStatus status, String code) {
    server
        .expect(requestTo("https://api.openai.test/v1/chat/completions"))
        .andRespond(
            withStatus(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    "{\"error\":{\"message\":\"details\",\"code\":\"%s\"}}".formatted(code)));
  }

  private void respondChoice(String message, String finishReason) {
    server
        .expect(requestTo("https://api.openai.test/v1/chat/completions"))
        .andRespond(
            withSuccess(
                """
                {"model":"test-model","choices":[{"finish_reason":"%s","message":%s}],
                 "usage":{"prompt_tokens":10,"completion_tokens":10}}
                """
                    .formatted(finishReason, message),
                MediaType.APPLICATION_JSON));
  }
}
