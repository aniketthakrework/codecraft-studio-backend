package com.algocraft.codecraft.service.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.exception.AiProviderException;
import com.algocraft.codecraft.exception.BudgetExceededException;
import com.algocraft.codecraft.service.ai.AiTextService.AiRequest;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AiTextServiceTest {

  record Idea(@NotBlank String title, @Min(1) int minutes) {}

  private final TextGenerationProvider provider = mock(TextGenerationProvider.class);
  private final AiUsageService usage = mock(AiUsageService.class);
  private final RenderedPrompt prompt = new RenderedPrompt("topic.generate", 2, "sys", "user");
  private final UUID projectId = UUID.randomUUID();
  private static ValidatorFactory validatorFactory;
  private AiTextService service;

  @BeforeAll
  static void createValidator() {
    validatorFactory = Validation.buildDefaultValidatorFactory();
  }

  @AfterAll
  static void closeValidator() {
    validatorFactory.close();
  }

  @BeforeEach
  void setUp() {
    when(provider.name()).thenReturn("openai");
    service =
        new AiTextService(
            provider, usage, JsonMapper.builder().build(), validatorFactory.getValidator());
  }

  @Test
  void returnsTypedValueWithMetadataAndRecordsUsage() {
    StructuredCompletion completion = completion("{\"title\":\"HashMap\",\"minutes\":9}");
    when(provider.generate(any())).thenReturn(completion);

    var result = service.generate(request());

    assertThat(result.value()).isEqualTo(new Idea("HashMap", 9));
    assertThat(result.metadata()).containsEntry("prompt", "topic.generate@v2");
    verify(usage).assertWithinBudget(provider);
    verify(usage).record(projectId, null, "openai", "topic.generate", completion, prompt);
  }

  @Test
  void stopsBeforeCallingProviderWhenBudgetIsReached() {
    doThrow(new BudgetExceededException("limit")).when(usage).assertWithinBudget(provider);

    assertThatThrownBy(() -> service.generate(request()))
        .isInstanceOf(BudgetExceededException.class);
    verify(provider, never()).generate(any());
  }

  @Test
  void malformedJsonIsRetryableButStillBilled() {
    when(provider.generate(any())).thenReturn(completion("not json"));

    assertThatThrownBy(() -> service.generate(request()))
        .isInstanceOf(AiProviderException.class)
        .hasMessageContaining("did not match Idea");
    verify(usage).record(eq(projectId), any(), any(), any(), any(), any());
  }

  @Test
  void outputFailingValidationIsRejected() {
    when(provider.generate(any())).thenReturn(completion("{\"title\":\"\",\"minutes\":0}"));

    assertThatThrownBy(() -> service.generate(request()))
        .isInstanceOf(AiProviderException.class)
        .hasMessageContaining("minutes")
        .hasMessageContaining("title");
  }

  private AiRequest<Idea> request() {
    return new AiRequest<>(
        "topic.generate", prompt, "idea", Map.of("type", "object"), Idea.class, projectId, null);
  }

  private static StructuredCompletion completion(String json) {
    return new StructuredCompletion(json, "m", 10, 20, new BigDecimal("0.001"));
  }
}
