package com.algocraft.codecraft.dto.response;

import java.math.BigDecimal;
import java.util.List;

/** This month's AI spend against the budget. Costs are estimates from configured token prices. */
public record AiUsageResponse(
    String month,
    String provider,
    String model,
    BigDecimal spentUsd,
    BigDecimal spentInr,
    BigDecimal budgetInr,
    BigDecimal remainingInr,
    List<OperationUsage> operations) {

  public record OperationUsage(
      String provider,
      String operation,
      long calls,
      long inputTokens,
      long outputTokens,
      BigDecimal costUsd) {}
}
