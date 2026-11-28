package com.algocraft.codecraft.service.ai;

import java.math.BigDecimal;

/**
 * Raw provider output plus metering.
 *
 * @param json the response body, expected to match the requested schema (not yet validated)
 * @param model the model that actually served the request
 * @param inputTokens prompt tokens billed
 * @param outputTokens completion tokens billed
 * @param costUsd estimated cost of this call
 */
public record StructuredCompletion(
    String json, String model, long inputTokens, long outputTokens, BigDecimal costUsd) {}
