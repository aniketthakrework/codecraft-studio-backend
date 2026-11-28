package com.algocraft.codecraft.exception;

/**
 * A transient AI provider failure (rate limit, server error, timeout, malformed output). Retryable:
 * the job worker re-queues the job with backoff.
 */
public class AiProviderException extends RuntimeException {

  public AiProviderException(String message) {
    super(message);
  }

  public AiProviderException(String message, Throwable cause) {
    super(message, cause);
  }
}
