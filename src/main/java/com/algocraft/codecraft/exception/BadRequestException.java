package com.algocraft.codecraft.exception;

/** The request is syntactically valid JSON but semantically unusable (e.g. a non-http URL). */
public class BadRequestException extends RuntimeException {

  public BadRequestException(String message) {
    super(message);
  }
}
