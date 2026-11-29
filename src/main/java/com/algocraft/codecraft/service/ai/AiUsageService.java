package com.algocraft.codecraft.service.ai;

import com.algocraft.codecraft.config.AiProperties;
import com.algocraft.codecraft.dto.response.AiUsageResponse;
import com.algocraft.codecraft.exception.BudgetExceededException;
import com.algocraft.codecraft.model.ApiUsage;
import com.algocraft.codecraft.repository.ApiUsageRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records every AI call and enforces the monthly budget (calendar month, local time). */
@Service
@Transactional(readOnly = true)
public class AiUsageService {

  private final ApiUsageRepository usage;
  private final AiProperties properties;
  private final TextGenerationProvider provider;
  private final Clock clock;

  public AiUsageService(
      ApiUsageRepository usage,
      AiProperties properties,
      TextGenerationProvider provider,
      Clock clock) {
    this.usage = usage;
    this.properties = properties;
    this.provider = provider;
    this.clock = clock;
  }

  /** Throws when this month's spend has reached the limit. Free providers are never blocked. */
  public void assertWithinBudget(TextGenerationProvider target) {
    assertWithinBudget(target.isFree());
  }

  /** Same check for any provider (text, voice, images); {@code free} providers are never blocked. */
  public void assertWithinBudget(boolean free) {
    if (free) {
      return;
    }
    BigDecimal spentInr = toInr(usage.totalCostSince(startOfMonth()));
    BigDecimal limit = properties.budget().monthlyLimitInr();
    if (spentInr.compareTo(limit) >= 0) {
      throw new BudgetExceededException(
          "Monthly AI budget reached: ₹%s spent of ₹%s. Raise AI_MONTHLY_BUDGET_INR to continue."
              .formatted(spentInr.setScale(2, RoundingMode.HALF_UP), limit));
    }
  }

  @Transactional
  public void record(
      UUID projectId,
      UUID jobId,
      String providerName,
      String operation,
      StructuredCompletion completion,
      RenderedPrompt prompt) {
    usage.save(
        new ApiUsage(
            projectId,
            jobId,
            providerName,
            operation,
            completion.model(),
            prompt == null ? null : prompt.name(),
            prompt == null ? null : prompt.version(),
            completion.inputTokens(),
            completion.outputTokens(),
            completion.costUsd()));
  }

  /** Text-to-speech usage: input units are characters, output units are seconds of audio. */
  @Transactional
  public void recordSpeech(
      UUID projectId,
      UUID jobId,
      String providerName,
      String operation,
      String model,
      long characters,
      long durationMs,
      BigDecimal costUsd) {
    usage.save(
        new ApiUsage(
            projectId,
            jobId,
            providerName,
            operation,
            model,
            null,
            null,
            characters,
            Math.round(durationMs / 1000.0),
            costUsd));
  }

  /** Image generation usage: input units are prompt characters, output units are images. */
  @Transactional
  public void recordImage(
      UUID projectId, UUID jobId, String providerName, String model, long promptChars, BigDecimal costUsd) {
    usage.save(
        new ApiUsage(
            projectId, jobId, providerName, "visual.image", model, null, null, promptChars, 1, costUsd));
  }

  public AiUsageResponse currentMonth() {
    YearMonth month = YearMonth.now(clock.withZone(ZoneId.systemDefault()));
    Instant since = startOfMonth();
    BigDecimal spentUsd = usage.totalCostSince(since).setScale(6, RoundingMode.HALF_UP);
    BigDecimal spentInr = toInr(spentUsd).setScale(2, RoundingMode.HALF_UP);
    BigDecimal limit = properties.budget().monthlyLimitInr();
    var operations =
        usage.summarizeSince(since).stream()
            .map(
                o ->
                    new AiUsageResponse.OperationUsage(
                        o.getProvider(),
                        o.getOperation(),
                        o.getCalls(),
                        o.getInputUnits(),
                        o.getOutputUnits(),
                        o.getCost().setScale(6, RoundingMode.HALF_UP)))
            .toList();
    return new AiUsageResponse(
        month.toString(),
        provider.name(),
        provider.model(),
        spentUsd,
        spentInr,
        limit,
        limit.subtract(spentInr).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP),
        operations);
  }

  private BigDecimal toInr(BigDecimal usd) {
    return usd.multiply(properties.budget().usdToInrRate());
  }

  private Instant startOfMonth() {
    ZoneId zone = ZoneId.systemDefault();
    return YearMonth.now(clock.withZone(zone)).atDay(1).atStartOfDay(zone).toInstant();
  }
}
