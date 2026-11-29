package com.algocraft.codecraft.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Grounded research settings ({@code codecraft.research.*}).
 *
 * @param fetcher how source pages are obtained
 * @param maxSources upper bound on AI-proposed sources read per run
 * @param promptCharsPerSource page text sent to the AI per source (bounds token cost)
 * @param storedCharsPerSource page text kept in the database per source
 * @param maxPageBytes downloads larger than this are cut off
 * @param timeout per-request download timeout
 * @param allowedDomains domains (and their subdomains) the AI may cite
 */
@Validated
@ConfigurationProperties(prefix = "codecraft.research")
public record ResearchProperties(
    @NotNull Fetcher fetcher,
    @Positive @Max(12) int maxSources,
    @Positive int promptCharsPerSource,
    @Positive int storedCharsPerSource,
    @Positive int maxPageBytes,
    @NotNull Duration timeout,
    @NotEmpty List<String> allowedDomains) {

  public enum Fetcher {
    /** HTTP when the AI provider is real, FAKE otherwise. */
    AUTO,
    HTTP,
    /** Canned pages from {@code classpath:fake-web/pages.json}; offline and deterministic. */
    FAKE
  }
}
