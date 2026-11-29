package com.algocraft.codecraft.service.visual;

import java.math.BigDecimal;

/**
 * Vendor-neutral illustration generation (PLAN.md §5). Used only for supporting imagery — never for
 * code, numbers or precise text, which are drawn programmatically.
 */
public interface ImageGenerationProvider {

  String name();

  String model();

  default boolean isFree() {
    return false;
  }

  GeneratedImage generate(String prompt);

  /**
   * @param image encoded image bytes (PNG/JPEG/WebP), any size
   */
  record GeneratedImage(byte[] image, String model, BigDecimal costUsd) {}
}
