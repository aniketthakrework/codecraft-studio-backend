package com.algocraft.codecraft.service.ai;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.algocraft.codecraft.config.AiProperties;
import com.algocraft.codecraft.exception.BudgetExceededException;
import com.algocraft.codecraft.repository.ApiUsageRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class AiUsageServiceTest {

  private final ApiUsageRepository repository = mock(ApiUsageRepository.class);
  private final TextGenerationProvider paid = mock(TextGenerationProvider.class);
  private final TextGenerationProvider free = new FakeTextGenerationProvider();

  // ₹2000 budget at ₹85/USD
  private final AiUsageService service =
      new AiUsageService(
          repository,
          new AiProperties(
              AiProperties.TextProvider.OPENAI,
              new AiProperties.Budget(new BigDecimal("2000"), new BigDecimal("85")),
              new AiProperties.OpenAi(null, "x", null, null, null, 1, Duration.ofSeconds(1))),
          paid,
          Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC));

  @Test
  void allowsCallsUnderBudget() {
    when(repository.totalCostSince(any())).thenReturn(new BigDecimal("23.52")); // ≈ ₹1999
    assertThatCode(() -> service.assertWithinBudget(paid)).doesNotThrowAnyException();
  }

  @Test
  void blocksCallsOnceBudgetIsReached() {
    when(repository.totalCostSince(any())).thenReturn(new BigDecimal("23.53")); // ≈ ₹2000.05
    assertThatThrownBy(() -> service.assertWithinBudget(paid))
        .isInstanceOf(BudgetExceededException.class)
        .hasMessageContaining("AI_MONTHLY_BUDGET_INR");
  }

  @Test
  void freeProviderIsNeverBlocked() {
    assertThatCode(() -> service.assertWithinBudget(free)).doesNotThrowAnyException();
    verify(repository, never()).totalCostSince(any());
  }
}
