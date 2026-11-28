package com.algocraft.codecraft.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Background job worker settings ({@code codecraft.jobs.*}).
 *
 * @param workerEnabled whether this instance polls and runs jobs
 * @param concurrency maximum jobs running at once (keeps the laptop usable)
 * @param pollInterval how often the worker looks for queued jobs
 * @param defaultMaxAttempts attempts before a job is marked FAILED
 * @param retryBackoff base delay before a retry; doubles on each further attempt
 */
@Validated
@ConfigurationProperties(prefix = "codecraft.jobs")
public record JobProperties(
    boolean workerEnabled,
    @Positive @Max(16) int concurrency,
    @NotNull Duration pollInterval,
    @Positive @Max(10) int defaultMaxAttempts,
    @NotNull Duration retryBackoff) {}
