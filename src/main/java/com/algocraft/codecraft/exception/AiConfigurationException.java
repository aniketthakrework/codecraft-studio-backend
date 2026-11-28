package com.algocraft.codecraft.exception;

/** The AI provider is misconfigured or rejected the request (bad key, unknown model, 4xx). */
public class AiConfigurationException extends NonRetryableException {

  public AiConfigurationException(String message) {
    super(message);
  }

  public AiConfigurationException(String message, Throwable cause) {
    super(message, cause);
  }
}
