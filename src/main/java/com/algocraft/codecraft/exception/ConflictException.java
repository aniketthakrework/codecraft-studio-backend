package com.algocraft.codecraft.exception;

/**
 * The request is valid but conflicts with the current state of a resource (business rule violation,
 * duplicate, stale version).
 */
public class ConflictException extends RuntimeException {

  public ConflictException(String message) {
    super(message);
  }

  public static void requireVersion(Long expected, long actual, String resource) {
    if (expected != null && expected != actual) {
      throw new ConflictException(
          "%s was modified by someone else (expected version %d, current %d). Reload and retry."
              .formatted(resource, expected, actual));
    }
  }
}
