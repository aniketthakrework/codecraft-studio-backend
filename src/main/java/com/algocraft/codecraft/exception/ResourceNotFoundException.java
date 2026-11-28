package com.algocraft.codecraft.exception;

import java.util.UUID;

public class ResourceNotFoundException extends RuntimeException {

  public ResourceNotFoundException(String resource, UUID id) {
    super("%s %s was not found".formatted(resource, id));
  }
}
