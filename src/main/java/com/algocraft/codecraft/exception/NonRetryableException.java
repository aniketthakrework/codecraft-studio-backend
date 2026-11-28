package com.algocraft.codecraft.exception;

/**
 * A failure that will not go away by trying again (bad configuration, rejected request, budget
 * reached). The job worker fails the job immediately instead of retrying. Any other exception
 * thrown by a job handler is treated as transient and retried.
 */
public class NonRetryableException extends RuntimeException {

  public NonRetryableException(String message) {
    super(message);
  }

  public NonRetryableException(String message, Throwable cause) {
    super(message, cause);
  }
}
